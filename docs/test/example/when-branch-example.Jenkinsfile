pipeline {
  agent any

  parameters {
    string(name: 'BRANCH', defaultValue: 'main', description: '')
  }

  stages {
    stage('构建') {
      steps {
        sh 'echo \'Building...\''
      }
    }

    stage('部署主分支') {
      when {
        branch 'main'
      }
      steps {
        echo '部署到生产环境'
      }
    }

    stage('部署特性分支') {
      when {
        branch 'feature/*'
      }
      steps {
        echo '部署到测试环境'
      }
    }
  }
}
