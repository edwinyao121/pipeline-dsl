pipeline {
  agent {
    label 'linux'
  }

  parameters {
    string(name: 'BRANCH', defaultValue: 'main', description: '')
  }

  stages {
    stage('Echo Step') {
      steps {
        echo '这是一个 echo 示例'
      }
    }

    stage('Shell Step') {
      steps {
        sh 'echo \'Hello Shell\''
      }
    }

    stage('Bat Step') {
      steps {
        bat 'echo Hello Windows'
      }
    }

    stage('Checkout Step') {
      steps {
        git branch: "${params.BRANCH}", credentialsId: 'git-credential', url: 'https://git.example.com/project/repo.git'
      }
    }

    stage('Maven Build Step') {
      steps {
        withEnv([
          "JAVA_HOME=${tool 'jdk17'}",
          "PATH+JDK=${tool 'jdk17'}/bin",
          "PATH+MAVEN=${tool 'maven3.9'}/bin"
        ]) {
          sh 'mvn clean package'
        }
      }
    }

    stage('NPM Build Step') {
      steps {
        sh 'npm ci'
        sh 'npm run build'
      }
    }

    stage('Docker Build Step') {
      steps {
        sh 'docker build -t my-app:v1.0.0 -f Dockerfile .'
      }
    }

    stage('Docker Push Step') {
      steps {
        sh 'docker push harbor.example.com/my-app:v1.0.0'
      }
    }

    stage('Archive Artifacts Step') {
      steps {
        sh 'mvn package -DskipTests'
        archiveArtifacts artifacts: 'target/*.jar', fingerprint: false
      }
    }

    stage('JUnit Report Step') {
      steps {
        sh 'mvn test'
        junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: false
      }
    }

    stage('Manual Approval Step') {
      steps {
        input message: '是否批准发布到生产环境？', submitter: 'admin,release-manager'
      }
    }

    stage('K8s Deploy Step') {
      steps {
        withCredentials([file(credentialsId: 'prod-kubeconfig', variable: 'KUBECONFIG')]) {
          sh 'kubectl --namespace production apply -f k8s/deployment.yaml'
        }
      }
    }
  }
}
