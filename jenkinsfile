pipeline {
    agent any

    stages {
        stage('checkout from git') {
            steps {
                git branch: 'prod', url: 'https://github.com/zeel09062001/bank-app.git'
                echo 'Building...'
            }
        }
        /*stage('Test') {
            steps {
                echo 'Testing...'
            }
        }
        stage('Deploy') {
            steps {
                echo 'Deploying...'
            }
        }*/
    }
}