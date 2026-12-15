pipeline {
    agent any

    environment {
        BACKEND_IMAGE   = "bank-backend"
        // Short git commit, so every build gets its own image tag and can be traced back to the code
        IMAGE_TAG       = sh(returnStdout: true, script: 'git rev-parse --short HEAD').trim()
        FRONTEND_IMAGE  = "bank-frontend"
        AWS_REGION  = "us-east-1"
        ECR_REGISTRY = "716145798645.dkr.ecr.us-east-1.amazonaws.com"
        BACKEND_FULL = "${ECR_REGISTRY}/${BACKEND_IMAGE}:${IMAGE_TAG}"
        FRONTEND_FULL = "${ECR_REGISTRY}/${FRONTEND_IMAGE}:${IMAGE_TAG}"
    }

    tools {
        maven 'maven'
        jdk 'jdk21'
    }

    stages {
        stage('checkout from git') {
            steps {
                git branch: 'prod', url: 'https://github.com/zeel09062001/bank-app.git'
                echo 'Building...'
            }
        }
        stage('maven compile') {
            steps {
                echo 'This is maven compile stage'
                dir('backend') {
                    sh 'mvn -B compile'
                }
            }
        }
        stage('frontend test') {
            steps {
                echo 'This is FRONTEND NODE JS test stage'
                dir('frontend') {
                    sh 'npm install'
                    sh 'npm test'
                }
            }
        }

        stage('file system scan by trivy') {
            steps {
                sh 'trivy fs --format table --output trivy-fs-report.txt --severity HIGH,CRITICAL .'
            }
            post {
                always {
                    archiveArtifacts artifacts: 'trivy-fs-report.txt', allowEmptyArchive: true
                }
            }
        }
        stage('sonar analysis and quality gate') {
            environment {
                SCANNER_HOME = tool 'sonarscanner'
            }
            steps {
                withSonarQubeEnv('sonarserver') {
                    sh '''

                        $SCANNER_HOME/bin/sonar-scanner \
                        -Dsonar.organization=zeel09062001 \
                        -Dsonar.projectKey=zeel09062001_novabank \
                        -Dsonar.projectName=novabank \
                        -Dsonar.sources=backend/src/main/java,frontend/server.js,frontend/public \
                        -Dsonar.tests=backend/src/test/java \
                        -Dsonar.java.binaries=backend/target/classes \
                        -Dsonar.exclusions=**/node_modules/**,**/trivy-*.txt \
                        -Dsonar.qualitygate.wait=true \
                        -Dsonar.qualitygate.timeout=60
                    '''
                }
            }
        }
        stage('Maven Package') {
            steps {
                echo 'This is Maven Package Stage'
                dir('backend') {
                    sh 'mvn -B package -DskipTests'
                }
            }
        }

        stage('Docker Build') {
            steps {
                echo 'Docker Build Started'
                sh '''
                    docker build --pull -t ${BACKEND_IMAGE}:${IMAGE_TAG} backend
                    docker build --pull -t ${FRONTEND_IMAGE}:${IMAGE_TAG} frontend
                '''
            }
        }

        stage('Image scan by Trivy') {
            steps {
                echo 'trivy scan started'
                sh '''
                for IMAGE in ${BACKEND_IMAGE}:${IMAGE_TAG} ${FRONTEND_IMAGE}:${IMAGE_TAG}; do
                TMPDIR=/var/lib/jenkins/tmp trivy image --no-progress --severity HIGH,CRITICAL --exit-code 0 $IMAGE
                done
             '''
            }
        }
        stage('AWS login to ECR') {
            steps {
                withCredentials([[ $class: 'AmazonWebServicesCredentialsBinding', credentialsId: 'aws-cred']]) {
                    echo 'AWS ECR Login Started'
                    sh '''
                aws ecr get-login-password --region $AWS_REGION | \
                docker login --username AWS --password-stdin $ECR_REGISTRY
                '''
                }
            }
        }
        stage('Docker PUSH to ECR') {
            steps {
                echo 'Docker Push Started'
                sh '''
            docker tag ${BACKEND_IMAGE}:${IMAGE_TAG} $BACKEND_FULL
            docker tag ${FRONTEND_IMAGE}:${IMAGE_TAG} $FRONTEND_FULL
            docker push $BACKEND_FULL
            docker push $FRONTEND_FULL
            '''
            }
        }

        stage('Kubernetes Deployment') {
            environment {
                EKS_CLUSTER = 'demoeks'
                K8S_NAMESPACE = 'bank'
            }
            steps {
                withCredentials([
                    [ $class: 'AmazonWebServicesCredentialsBinding', credentialsId: 'aws-cred'],
                    string(credentialsId: 'db-password', variable: 'DB_PASSWORD')
                ]) {
                    script {
                        echo 'AWS Login to EKS Started'
                        sh 'aws eks update-kubeconfig --region $AWS_REGION --name $EKS_CLUSTER'
                        echo 'Namespace and deployment in progress'
                        sh '''
                kubectl apply -f k8s-simple/ns.yaml
                # The database password comes from the Jenkins credential "db-password", never from git.
                # It is piped in on stdin so it does not appear in the process list or the build log.
                printf '%s' "$DB_PASSWORD" | kubectl create secret generic db-secret -n $K8S_NAMESPACE \
                    --from-literal=POSTGRES_DB=bank \
                    --from-literal=POSTGRES_USER=bank \
                    --from-file=POSTGRES_PASSWORD=/dev/stdin \
                    --dry-run=client -o yaml | kubectl apply -f -
                SECRET_VERSION=$(kubectl get secret db-secret -n $K8S_NAMESPACE -o jsonpath='{.metadata.resourceVersion}')
                # The manifests say ":latest"; swap in this build's tag so Kubernetes sees a change and rolls out.
                # The secret version is added too, so a password change restarts the backend pods.
                sed -e "s|:latest|:${IMAGE_TAG}|" -e "s|SECRET_VERSION|${SECRET_VERSION}|" k8s-simple/backend.yaml | kubectl apply -f -
                sed "s|:latest|:${IMAGE_TAG}|" k8s-simple/frontend.yaml | kubectl apply -f -
                # Fail the build if the new pods do not become ready
                kubectl rollout status deployment/backend  -n $K8S_NAMESPACE --timeout=180s
                kubectl rollout status deployment/frontend -n $K8S_NAMESPACE --timeout=180s
                '''
                    }
                }
            }
        }
    }
}
