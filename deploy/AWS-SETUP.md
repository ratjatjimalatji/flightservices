# One-time AWS and GitHub setup for the CI/CD pipeline

The workflow in `.github/workflows/ci-cd.yml` needs these once. Replace the placeholders:

| Placeholder | Where to find it |
|---|---|
| `<ACCOUNT_ID>` | AWS console, account menu (top right): 12 digits |
| `<REGION>` | `eu-north-1` (Stockholm) |
| `<ECR_REPO>` | ECR repository name, e.g. `malatji/flight-project` |
| `<INSTANCE_ID>` | EC2 > Instances, `i-...` |
| `<GITHUB_REPO>` | `owner/name`, e.g. `ratjatjimalatji/flightservices` |

## 1. ECR repository

Create a private repository `<ECR_REPO>`, tag immutability **off** (the pipeline re-pushes `latest`).
Lifecycle policy: rule 1 expires untagged images after 1 day; rule 2 (image status *Any*) keeps
only the 3 newest.

## 2. Let GitHub log in to AWS without keys (OIDC)

IAM > **Identity providers** > Add provider:
- Provider type: **OpenID Connect**
- Provider URL: `https://token.actions.githubusercontent.com`
- Audience: `sts.amazonaws.com`

## 3. Role that GitHub Actions uses

IAM > **Roles** > Create role > **Custom trust policy**, paste:

```json
{
  "Version": "2012-10-17",
  "Statement": [{
    "Effect": "Allow",
    "Principal": { "Federated": "arn:aws:iam::<ACCOUNT_ID>:oidc-provider/token.actions.githubusercontent.com" },
    "Action": "sts:AssumeRoleWithWebIdentity",
    "Condition": {
      "StringEquals": {
        "token.actions.githubusercontent.com:aud": "sts.amazonaws.com",
        "token.actions.githubusercontent.com:sub": "repo:<GITHUB_REPO>:environment:production"
      }
    }
  }]
}
```

The `sub` condition means only jobs in this repository that run in the **production** environment
can use the role: not forks, not other repositories, not pull requests.

Skip the permission list, name the role `github-actions-flightservices`, create it. Then open it >
**Add permissions** > **Create inline policy** > JSON:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    { "Sid": "EcrLogin", "Effect": "Allow", "Action": "ecr:GetAuthorizationToken", "Resource": "*" },
    {
      "Sid": "EcrPush", "Effect": "Allow",
      "Action": [
        "ecr:BatchCheckLayerAvailability", "ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer",
        "ecr:InitiateLayerUpload", "ecr:UploadLayerPart", "ecr:CompleteLayerUpload", "ecr:PutImage"
      ],
      "Resource": "arn:aws:ecr:<REGION>:<ACCOUNT_ID>:repository/<ECR_REPO>"
    },
    {
      "Sid": "RunDeployOnInstance", "Effect": "Allow", "Action": "ssm:SendCommand",
      "Resource": [
        "arn:aws:ec2:<REGION>:<ACCOUNT_ID>:instance/<INSTANCE_ID>",
        "arn:aws:ssm:<REGION>::document/AWS-RunShellScript"
      ]
    },
    { "Sid": "ReadDeployResult", "Effect": "Allow", "Action": "ssm:GetCommandInvocation", "Resource": "*" }
  ]
}
```

Name it `deploy-flightservices`. Copy the role's **ARN** (`arn:aws:iam::<ACCOUNT_ID>:role/github-actions-flightservices`).

## 4. Role for the EC2 instance

IAM > Roles > Create role > **AWS service** > **EC2**. Add the managed policies
`AmazonSSMManagedInstanceCore` (lets SSM run the deploy) and `AmazonEC2ContainerRegistryReadOnly`
(lets the instance pull the image). Name it `ec2-flightservices`.

EC2 > Instances > select the instance > **Actions > Security > Modify IAM role** > choose
`ec2-flightservices` > Update. After a few minutes the instance shows as **Online** in
Systems Manager > **Fleet Manager** (restart the agent if not: `sudo systemctl restart amazon-ssm-agent`).

## 5. The instance

- Docker: `sudo dnf install -y docker && sudo systemctl enable --now docker`
- `~/application-local.properties` (DB password, `app.jwt.secret`) stays where it is; the container
  mounts it read-only.
- Recommended on a 1 GB instance, a 2 GB swap file:
  ```bash
  sudo dd if=/dev/zero of=/swapfile bs=1M count=2048 && sudo chmod 600 /swapfile
  sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab
  ```

## 6. GitHub repository settings

- Settings > Secrets and variables > Actions > **Variables**:
  `AWS_ROLE_ARN` = role ARN from step 3, `EC2_INSTANCE_ID` = `<INSTANCE_ID>`
- Settings > **Environments** > New environment `production`. Optional: **Required reviewers** (you),
  so every deploy waits for your approval.

## 7. First deploy

Deploys run on a push to `master`, or by hand: **Actions > CI/CD > Run workflow**, pick a branch.
The first deploy stops the old `nohup java -jar flightservices.jar` and starts the container. Check:

```bash
docker ps
docker logs --tail 50 flightservices
curl http://localhost:8080/flightservices/actuator/health
```

To go back to the plain jar: `docker rm -f flightservices`, then `nohup java -jar flightservices.jar > app.log 2>&1 &`.
