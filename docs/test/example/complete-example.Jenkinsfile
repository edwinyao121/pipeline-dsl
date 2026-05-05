pipeline {
  agent {
    label 'linux && docker'
  }

  parameters {
    string(name: 'BRANCH', defaultValue: 'main', description: '代码分支')
    choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'prod'], description: '部署环境')
  }

  environment {
    APP_NAME = 'demo-app'
    REGISTRY = 'harbor.example.com'
    DOCKER_CREDENTIAL = credentials('docker-login-token')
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

    stage('镜像构建') {
      steps {
        sh "docker build -t demo-app:${BUILD_NUMBER} -f Dockerfile ."
      }
    }

    stage('部署测试环境') {
      when {
        environment name: 'DEPLOY_ENV', value: 'test'
      }
      steps {
        withCredentials([file(credentialsId: 'test-kubeconfig', variable: 'KUBECONFIG')]) {
          sh 'kubectl --namespace default apply -f deploy/test.yaml'
        }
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
