pipeline {
  agent {
    label 'linux && docker'
  }

  parameters {
    string(name: 'BRANCH', defaultValue: 'main', description: '代码分支')
    choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'prod'], description: '部署环境')
    booleanParam(name: 'SKIP_TEST', defaultValue: false, description: '是否跳过测试')
  }

  environment {
    APP_NAME = 'demo-app'
    REGISTRY = 'harbor.example.com'
  }

  stages {
    stage('代码拉取') {
      steps {
        git branch: "${params.BRANCH}", credentialsId: 'git-token', url: 'https://git.example.com/demo/demo-app.git'
      }
    }

    stage('应用构建') {
      steps {
        withEnv([
          "JAVA_HOME=${tool 'jdk17'}",
          "PATH+JDK=${tool 'jdk17'}/bin",
          "PATH+MAVEN=${tool 'maven3.8'}/bin"
        ]) {
          sh 'mvn clean package -DskipTests'
        }
      }
    }

    stage('单元测试') {
      steps {
        sh 'mvn test'
      }
    }

    stage('打包部署包') {
      steps {
        sh 'tar -czf target/app.tar.gz -C target/classes .'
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
    always {
      echo '清理资源'
    }
  }
}
