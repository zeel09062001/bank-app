# NovaBank: CI/CD pipeline to Amazon EKS

A two-tier banking application that is built, scanned, containerized and deployed to Kubernetes by a single Jenkins pipeline. Every image is tagged with the git commit it was built from.

![NovaBank running on EKS](docs/images/app.jpg)

## Architecture

```mermaid
flowchart LR
    dev[Push to prod] --> jenkins

    subgraph ci[Jenkins on EC2]
        jenkins[Build and test] --> scan[Trivy and SonarQube] --> image[Docker build]
    end

    image -->|push| ecr[(Amazon ECR)]
    image -->|kubectl apply| eks

    subgraph aws[AWS VPC]
        ecr -.->|pull| eks
        subgraph eks[EKS namespace: bank]
            fe[frontend x2<br/>Node.js :3000] -->|/api| be[backend x2<br/>Spring Boot :8080]
        end
        lb[Load balancer :80] --> fe
        be -->|SQL :5432| rds[(Amazon RDS<br/>PostgreSQL 16)]
    end

    user[Browser] --> lb
```

| Part | Technology | Role |
|---|---|---|
| Frontend | Node.js 24, Express | Serves the web UI and forwards `/api` requests to the backend |
| Backend | Java 21, Spring Boot, Maven | REST API for accounts, deposits, withdrawals and transfers |
| Database | PostgreSQL 16 on Amazon RDS | Tables and sample data are created by Flyway on first start |

## Pipeline

Defined in the [`Jenkinsfile`](Jenkinsfile). Stages run in order and stop at the first failure.

| # | Stage | What it does |
|---|---|---|
| 1 | checkout from git | Clones the `prod` branch |
| 2 | maven compile | Compiles the backend |
| 3 | frontend test | `npm install` and syntax checks |
| 4 | file system scan by trivy | Scans dependencies for HIGH and CRITICAL vulnerabilities |
| 5 | sonar analysis and quality gate | Static analysis on SonarQube Cloud; waits for the quality gate |
| 6 | Maven Package | Builds `app.jar` |
| 7 | Docker Build | Builds the backend and frontend images |
| 8 | Image scan by Trivy | Scans both images |
| 9 | AWS login to ECR | Signs Docker in to ECR with a Jenkins-stored credential |
| 10 | Docker PUSH to ECR | Pushes both images, tagged with the short commit hash |
| 11 | Kubernetes Deployment | Applies the manifests with the new tag and waits until the new pods pass their health checks |

![Jenkins stage view](docs/images/jenkins-stages.jpg)

The top row is a full run: all 11 stages in about a minute and a half.

## Repository layout

```
backend/        Spring Boot API and its multi-stage Dockerfile
frontend/       Express server, static UI and its Dockerfile
k8s-simple/     Namespace, Deployments and Services
Jenkinsfile     The pipeline
db.sh           Creates the RDS instance, subnet group and security group
```

## Container images

- **Backend:** multi-stage build. Maven and the JDK are used only in the build stage; the final image has a JRE and `app.jar`, and runs as a non-root user.
- **Frontend:** production dependencies only, package managers removed, runs as a non-root user.

Each build pushes both images to Amazon ECR tagged with the short commit hash:

![ECR images tagged by commit](docs/images/ecr.jpg)

## Infrastructure

The VPC, EKS cluster and node groups are created with Terraform from two companion repositories:

- [eks-main](https://github.com/zeel09062001/eks-main): root configuration and the GitHub Actions workflow
- [aws-eks](https://github.com/zeel09062001/aws-eks): reusable `vpc`, `eks` and `ecr` modules

| Resource | Details |
|---|---|
| EKS cluster | `demoeks`, Kubernetes 1.35, three `t3.medium` nodes in private subnets |
| ECR | `bank-backend` and `bank-frontend` repositories |
| RDS | `novabank-db`, PostgreSQL 16, `db.t3.micro`, reachable only from inside the VPC and one admin IP |

Jenkins uses a dedicated IAM user limited to pushing images and describing the cluster, plus an EKS access entry created through Terraform.

![EKS cluster](docs/images/eks.jpg)

## Security and quality checks

- **Trivy** scans the source tree and both images.
- **SonarQube Cloud** runs static analysis, and the pipeline waits for the quality gate.
- **Health probes:** the backend is only marked ready when it can reach the database, so a bad release fails the build and the previous pods keep serving.
- **No secrets in git:** the AWS keys and the database password are Jenkins credentials. The pipeline creates the Kubernetes Secret `db-secret` from them at deploy time, and the backend pods restart when the password changes.

![SonarQube Cloud quality gate](docs/images/sonar.jpg)

## Running it yourself

Prerequisites: an EKS cluster (see `eks-main`), and a Jenkins server with JDK 21, Maven, Node.js, Docker, Trivy, the AWS CLI and `kubectl`.

1. Create the database, then copy the endpoint it prints into `DB_HOST` in `k8s-simple/backend.yaml`. The script reads the password from the `DB_PASS` environment variable, so type it at the prompt:

   ```bash
   read -rs DB_PASS && export DB_PASS
   bash db.sh
   ```

2. Create the two ECR repositories:

   ```bash
   aws ecr create-repository --repository-name bank-backend --region us-east-1
   aws ecr create-repository --repository-name bank-frontend --region us-east-1
   ```

3. In Jenkins, add an AWS credential with the ID `aws-cred`, a "Secret text" credential with the ID `db-password` holding the database password, a SonarQube server named `sonarserver`, and tools named `maven`, `jdk21` and `sonarscanner`.
4. Create a pipeline job that reads the `Jenkinsfile` from the `prod` branch, and run it.
5. Get the application address:

   ```bash
   kubectl get svc frontend -n bank
   ```

## Planned improvements

- Add JaCoCo coverage and more unit tests
- Fail the build on new HIGH or CRITICAL image vulnerabilities
- Add resource requests and limits
- Limit the Jenkins user to the `bank` namespace instead of cluster admin
- Trigger the pipeline from a GitHub webhook

## Acknowledgement

The NovaBank application code comes from the sample project used in my DevOps course. The pipeline setup, AWS infrastructure, deployment and troubleshooting are my own work.
