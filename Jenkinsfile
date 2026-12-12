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
                directory('backend') {
                    sh 'mvn -B compile'
                }
            }
        }
        /*stage('Deploy') {
            steps {
                echo 'Deploying...'
            }
        }*/
    }
}