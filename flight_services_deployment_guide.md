# Flight Services – EC2 Deployment & Run Guide

Quick-reference commands to upload, start, and manage `flightservices.jar` on your AWS EC2 instance.

> **Note:** If you stop and restart your EC2 instance without an Elastic IP, your public IP (`13.48.192.0`) will change. Update the IP in the commands below if that happens.

---

## 0. get the public iPV4 link from EC2

replace it with *13.48.192.0* in this file

## 1. Upload the JAR File from Windows to EC2

Open **Command Prompt** or **PowerShell** on Windows and run:

```cmd
scp -i "C:\Users\User\.ssh\AWSKeys.pem" "C:\Users\User\OneDrive\Documents\GitHub\flightservices\out\artifacts\flightservices_jar\flightservices.jar" ec2-user@13.48.192.0:~/
```

---

## 2. Connect to EC2 via SSH

```cmd
ssh -i "C:\Users\User\.ssh\AWSKeys.pem" ec2-user@13.48.192.0
```

---

## 3. Ensure MariaDB Is Running (On EC2)

Check if the database service is active:

```bash
sudo systemctl status mariadb
```

If it is not running, start it:

```bash
sudo systemctl start mariadb
```

---

## 4. Stop Any Previous Version of the App (On EC2)

If `flightservices.jar` is already running in the background, stop it before starting the new version:

```bash
pkill -f flightservices.jar
```

---

## 5. Run the Application (On EC2)

### Option A: Run in the Foreground (for quick testing)
Logs appear directly in your terminal. Press `Ctrl + C` to stop the app.

```bash
java -jar flightservices.jar
```

### Option B: Run in the Background (stays live after closing SSH)
```bash
nohup java -jar flightservices.jar > app.log 2>&1 &
```

Watch the live logs (press `Ctrl + C` to exit the log view without stopping the app):

```bash
tail -f app.log
```

---

## 6. Useful Quick Checks (On EC2)

**Verify the JAR file is present:**
```bash
ls -lh flightservices.jar
```

**Log into MariaDB:**
```bash
mysql -u root -p
```