// Declarative pipeline for the mini-bank monorepo (multibranch job: `when { branch 'main' }` needs it).
// Plugins: Pipeline, Docker Pipeline, Credentials Binding, JUnit, Workspace Cleanup.
// Needs on the agent: Docker (Testcontainers + image builds), kubectl, kustomize.
// Credentials (Jenkins > Credentials): 'registry-creds' (username/password), 'kubeconfig-dev' (secret file).
pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()                 // one deploy at a time
        buildDiscarder(logRotator(numToKeepStr: '20'))
        timeout(time: 45, unit: 'MINUTES')
    }

    environment {
        REGISTRY  = 'registry.example.com/minibank'
        // Testcontainers inside a Docker agent talks to the host's Docker through the mounted socket
        TESTCONTAINERS_RYUK_DISABLED = 'false'
    }

    stages {
        stage('Init') {
            steps {
                script {
                    // immutable image tag = short commit id, never 'latest' in a cluster
                    env.IMAGE_TAG = sh(script: 'git rev-parse --short=8 HEAD', returnStdout: true).trim()
                }
                echo "Building ${env.IMAGE_TAG}"
            }
        }

        stage('Test') {
            // Unit, slice and Testcontainers integration tests; services in parallel, each on its own JDK
            parallel {
                stage('account-service (JDK 21)') {
                    agent { docker { image 'maven:3.9-eclipse-temurin-21'; args '-v /var/run/docker.sock:/var/run/docker.sock -v $HOME/.m2:/root/.m2'; reuseNode true } }
                    steps { dir('account-service') { sh 'mvn -B -ntp verify' } }
                    post { always { junit allowEmptyResults: true, testResults: 'account-service/target/surefire-reports/*.xml' } }
                }
                stage('transfer-service (JDK 11)') {
                    agent { docker { image 'maven:3.9-eclipse-temurin-11'; args '-v /var/run/docker.sock:/var/run/docker.sock -v $HOME/.m2:/root/.m2'; reuseNode true } }
                    steps { dir('transfer-service') { sh 'mvn -B -ntp verify' } }
                    post { always { junit allowEmptyResults: true, testResults: 'transfer-service/target/surefire-reports/*.xml' } }
                }
                stage('notification-service (JDK 21)') {
                    agent { docker { image 'maven:3.9-eclipse-temurin-21'; args '-v /var/run/docker.sock:/var/run/docker.sock -v $HOME/.m2:/root/.m2'; reuseNode true } }
                    steps { dir('notification-service') { sh 'mvn -B -ntp verify' } }
                    post { always { junit allowEmptyResults: true, testResults: 'notification-service/target/surefire-reports/*.xml' } }
                }
            }
        }

        stage('Build images') {
            when { branch 'main' }
            steps {
                script {
                    ['account-service', 'transfer-service', 'notification-service'].each { svc ->
                        sh "docker build -t ${REGISTRY}/${svc}:${IMAGE_TAG} ${svc}"
                    }
                }
            }
        }

        stage('Push images') {
            when { branch 'main' }
            steps {
                withCredentials([usernamePassword(credentialsId: 'registry-creds', usernameVariable: 'REG_USER', passwordVariable: 'REG_PASS')]) {
                    sh 'echo "$REG_PASS" | docker login registry.example.com -u "$REG_USER" --password-stdin'
                    script {
                        ['account-service', 'transfer-service', 'notification-service'].each { svc ->
                            sh "docker push ${REGISTRY}/${svc}:${IMAGE_TAG}"
                        }
                    }
                }
            }
        }

        stage('Deploy to dev') {
            when { branch 'main' }
            steps {
                withCredentials([file(credentialsId: 'kubeconfig-dev', variable: 'KUBECONFIG')]) {
                    dir('k8s/overlays/dev') {
                        // pin the images to this build's tag (in the workspace only, not committed)
                        sh """
                          kustomize edit set image \
                            minibank/account-service=${REGISTRY}/account-service:${IMAGE_TAG} \
                            minibank/transfer-service=${REGISTRY}/transfer-service:${IMAGE_TAG} \
                            minibank/notification-service=${REGISTRY}/notification-service:${IMAGE_TAG}
                          kubectl apply -k .
                        """
                    }
                    // fail the build if the new pods do not become ready (readiness probes)
                    sh '''
                      for d in account-service transfer-service notification-service; do
                        kubectl -n minibank-dev rollout status deployment/$d --timeout=300s
                      done
                    '''
                }
            }
            post {
                failure {
                    withCredentials([file(credentialsId: 'kubeconfig-dev', variable: 'KUBECONFIG')]) {
                        // automatic rollback to the previous ReplicaSet
                        sh '''
                          for d in account-service transfer-service notification-service; do
                            kubectl -n minibank-dev rollout undo deployment/$d || true
                          done
                        '''
                    }
                }
            }
        }

        stage('Smoke test') {
            when { branch 'main' }
            steps {
                withCredentials([file(credentialsId: 'kubeconfig-dev', variable: 'KUBECONFIG')]) {
                    sh '''
                      for d in account-service:8080 transfer-service:8082 notification-service:8083; do
                        name="smoke-${BUILD_NUMBER}-${d%%:*}"
                        kubectl -n minibank-dev run "$name" --rm -i --restart=Never --image=curlimages/curl -- \
                          curl -fsS "http://$d/actuator/health/readiness"
                      done
                    '''
                }
            }
        }

        // Production: same images (promoted by tag, never rebuilt), after a human approval
        stage('Approve production') {
            when { branch 'main' }
            steps {
                timeout(time: 1, unit: 'DAYS') {
                    input message: "Deploy ${IMAGE_TAG} to production?", ok: 'Deploy'
                }
            }
        }
        // stage('Deploy to prod') { ... same as dev with k8s/overlays/prod and 'kubeconfig-prod' ... }
    }

    post {
        always { cleanWs() }
    }
}
