pipeline {
  agent {
    label 'linux'
  }

  stages {
    stage('代码拉取') {
      steps {
        git branch: 'main', credentialsId: 'git-token', url: 'https://git.example.com/demo/project.git'
      }
    }

    stage('并行测试') {
      parallel {
        stage('单元测试') {
          steps {
            sh 'mvn test'
          }
        }

        stage('代码扫描') {
          steps {
            sh 'mvn sonar:sonar'
          }
        }

        stage('安全扫描') {
          steps {
            sh 'mvn security:check'
          }
        }
      }
    }

    stage('构建打包') {
      steps {
        sh 'mvn clean package -DskipTests'
      }
    }
  }

  post {
    success {
      echo '流水线执行成功'
    }

    failure {
      echo '流水线执行失败'
    }
  }
}
