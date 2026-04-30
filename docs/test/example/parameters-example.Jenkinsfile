pipeline {
  agent any

  parameters {
    string(name: 'BRANCH_NAME', defaultValue: 'main', description: '代码分支名称')
    string(name: 'VERSION', defaultValue: '1.0.0', description: '版本号')
    choice(name: 'DEPLOY_ENV', choices: ['dev', 'test', 'staging', 'prod'], description: '部署环境')
    choice(name: 'BUILD_TYPE', choices: ['debug', 'release'], description: '构建类型')
    booleanParam(name: 'ENABLE_COVERAGE', defaultValue: true, description: '是否生成覆盖率报告')
    booleanParam(name: 'PUSH_IMAGE', defaultValue: false, description: '是否推送镜像')
  }

  stages {
    stage('参数展示') {
      steps {
        echo '分支: ${params.BRANCH_NAME}, 环境: ${params.DEPLOY_ENV}'
      }
    }
  }
}
