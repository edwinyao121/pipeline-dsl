pipeline {
  agent any

  parameters {
    choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'prod'], description: '部署环境')
  }

  stages {
    stage('部署开发环境') {
      when {
        environment name: 'DEPLOY_ENV', value: 'dev'
      }
      steps {
        echo '部署到开发环境'
      }
    }

    stage('部署测试环境') {
      when {
        environment name: 'DEPLOY_ENV', value: 'test'
      }
      steps {
        echo '部署到测试环境'
      }
    }

    stage('部署生产环境') {
      when {
        environment name: 'DEPLOY_ENV', value: 'prod'
      }
      steps {
        echo '部署到生产环境'
      }
    }
  }
}
