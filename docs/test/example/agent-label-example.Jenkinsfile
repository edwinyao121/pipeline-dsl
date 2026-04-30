pipeline {
  agent {
    label 'linux && docker'
  }

  stages {
    stage('环境检查') {
      steps {
        sh 'docker version'
      }
    }
  }
}
