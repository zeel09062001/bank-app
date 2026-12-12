pipeline {
    agent any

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

        
    }
}