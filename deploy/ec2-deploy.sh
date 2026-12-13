#!/usr/bin/env bash
# Runs ON the EC2 instance (sent by the GitHub workflow through SSM Run Command, as root).
# Pulls the new image from ECR, swaps the container, checks health, rolls back on failure.
#
# Needs: IMAGE (full ECR image with tag), set by the workflow.
# One-time setup on the instance: Docker installed and running, an instance role that can
# read ECR, and /home/ec2-user/application-local.properties (DB password, JWT secret).
set -euo pipefail

: "${IMAGE:?IMAGE is not set}"
NAME=flightservices
REGISTRY="${IMAGE%%/*}"
REGION="$(echo "$REGISTRY" | cut -d. -f4)"
CONFIG=/home/ec2-user/application-local.properties
HEALTH=http://localhost:8080/flightservices/actuator/health
# The config file is private to ec2-user (mode 600); run the app as that user so it can read it.
RUN_AS="$(id -u ec2-user):$(id -g ec2-user)"

log() { echo "[deploy] $*"; }

[ -f "$CONFIG" ] || { log "Missing $CONFIG (DB password and JWT_SECRET)"; exit 1; }

log "Logging in to $REGISTRY"
aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRY" >/dev/null

log "Pulling $IMAGE"
docker pull --quiet "$IMAGE"

# Remember what is running now, to roll back to it.
PREVIOUS="$(docker inspect --format '{{.Config.Image}}' "$NAME" 2>/dev/null || true)"

start() {
  docker rm -f "$NAME" >/dev/null 2>&1 || true
  # --network host: the app listens on the host's port 8080 and reaches MariaDB on localhost:3306.
  docker run -d --name "$NAME" --restart unless-stopped --network host \
    --user "$RUN_AS" \
    -v "$CONFIG:/app/application-local.properties:ro" \
    "$1" >/dev/null
}

healthy() {
  for _ in $(seq 1 90); do
    curl -fs "$HEALTH" >/dev/null 2>&1 && return 0
    sleep 1
  done
  return 1
}

# Before the first container deploy, the app ran as a plain jar (nohup java -jar). Stop it.
# [s] stops pkill from matching this script's own command line.
pkill -f "java -jar flightservice[s].jar" && sleep 3 || true

log "Starting $IMAGE"
start "$IMAGE"
if healthy; then
  log "Healthy: $IMAGE"
  docker image prune -f >/dev/null
  exit 0
fi

log "Health check failed. Last log lines:"
docker logs --tail 40 "$NAME" 2>&1 || true
if [ -n "$PREVIOUS" ] && [ "$PREVIOUS" != "$IMAGE" ]; then
  log "Rolling back to $PREVIOUS"
  start "$PREVIOUS"
  healthy && log "Rolled back; the previous version is running." || log "Rollback is not healthy either."
fi
exit 1
