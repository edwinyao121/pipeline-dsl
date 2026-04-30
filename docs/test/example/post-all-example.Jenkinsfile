pipeline {
  agent any

  stages {
    stage('构建') {
      steps {
        sh 'echo \'Building...\''
      }
    }
  }

  post {
    success {
      echo '✅ 流水线执行成功'
    }

    failure {
      echo '❌ 流水线执行失败'
    }

    always {
      echo '📋 无论成功失败都会执行'
    }
  }
}
