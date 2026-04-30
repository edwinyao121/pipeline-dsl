pipeline {
  agent any

  environment {
    APP_NAME = 'my-app'
    APP_VERSION = '1.0.0'
    REGISTRY_URL = 'harbor.example.com'
    GIT_CREDENTIAL = credentials('git-secret')
    NEXUS_CREDENTIAL = credentials('nexus-auth')
  }

  stages {
    stage('显示环境变量') {
      steps {
        echo '应用名称: ${APP_NAME}'
        sh 'echo $REGISTRY_URL'
      }
    }
  }
}
