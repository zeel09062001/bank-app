pipeline {
    agent any

    environment {
        TMPDIR = '/var/lib/jenkins/tmp'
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

        stage('docker build') {
            steps {
                sh 'docker build -t zshekhaliya/novabank-backend:$BUILD_NUMBER backend'
                sh 'docker build -t zshekhaliya/novabank-frontend:$BUILD_NUMBER frontend'
            }
        }
        stage('image scan by trivy') {
            steps {
                sh 'trivy image --severity HIGH,CRITICAL zshekhaliya/novabank-backend:$BUILD_NUMBER'
                sh 'trivy image --severity HIGH,CRITICAL zshekhaliya/novabank-frontend:$BUILD_NUMBER'
            }
        }
        stage('docker push') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub', usernameVariable: 'DH_USER', passwordVariable: 'DH_PASS')]) {
                    sh 'echo $DH_PASS | docker login -u $DH_USER --password-stdin'
                    sh 'docker push zshekhaliya/novabank-backend:$BUILD_NUMBER'
                    sh 'docker push zshekhaliya/novabank-frontend:$BUILD_NUMBER'
                }
            }
        }
    }
}
