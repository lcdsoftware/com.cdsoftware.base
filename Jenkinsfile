pipeline {
    agent none

    options {
        disableConcurrentBuilds()
        buildDiscarder(logRotator(artifactNumToKeepStr: '1'))
    }

    environment {
        PLUGIN_NAME = 'com.cdsoftware.base'
        IDEMPIERE_VERSION = '13.0.0'
    }

    stages {
        stage('Init') {
            agent any
            steps {
                script {
                    currentBuild.description = "${env.PLUGIN_NAME}-${env.IDEMPIERE_VERSION}.${env.BUILD_NUMBER}"
                }
            }
        }

        stage('Validate') {
            agent {
                docker {
                    image 'idempiereofficial/idempiere:source-release-13.0'
                    args "--entrypoint='' ${env.IDEMPIERE_M2_CACHE_MOUNT ?: ''}"
                }
            }
            steps {
                sh './ci/validate-branch.sh "${BRANCH_NAME}" "${CHANGE_BRANCH:-}" "${CHANGE_TARGET:-}"'
                sh './ci/validate-plugin.sh'
            }
        }

        stage('Compile') {
            agent {
                docker {
                    image 'idempiereofficial/idempiere:source-release-13.0'
                    args "--entrypoint='' ${env.IDEMPIERE_M2_CACHE_MOUNT ?: ''}"
                }
            }
            environment {
                MAVEN_ARGS = '-B -Drevision=13.0.0-SNAPSHOT -DskipTests=false'
            }
            steps {
                dir('target-platform') {
                    git branch: '13.0',
                        url: 'https://github.com/ingeint/idempiere-target-platform-plugin.git'
                    sh 'rm -f TargetPlatformPomGenerator*.class TargetPlatformPluginTagger*.class'
                    sh 'rm -rf target release'
                    sh './plugin-builder build ../${PLUGIN_NAME} ../${PLUGIN_NAME}.test'
                    sh '../ci/validate-artifacts.sh target "${BUILD_NUMBER}"'
                }

                // Como tambien se compila .test, seleccionar SOLO el JAR cuyo
                // Bundle-SymbolicName corresponde al plugin principal.
                sh '''#!/usr/bin/env bash
set -Eeuo pipefail
rm -rf dist
mkdir -p dist
shopt -s nullglob

candidates=(target-platform/target/*-"${IDEMPIERE_VERSION}.${BUILD_NUMBER}".jar)
[[ ${#candidates[@]} -gt 0 ]] || {
    echo 'ERROR: no hay JARs con la version esperada en target-platform/target' >&2
    ls -lah target-platform/target || true
    exit 1
}

TMP_MANIFEST=$(mktemp -d)
trap 'rm -rf "$TMP_MANIFEST"' EXIT
MATCHES=()
for source_jar in "${candidates[@]}"; do
    absolute_jar=$(realpath "$source_jar")
    rm -rf "$TMP_MANIFEST/META-INF"
    (cd "$TMP_MANIFEST" && jar xf "$absolute_jar" META-INF/MANIFEST.MF)
    manifest=$(tr -d '\\r' < "$TMP_MANIFEST/META-INF/MANIFEST.MF")
    symbolic=$(printf '%s\\n' "$manifest" | sed -n 's/^Bundle-SymbolicName: //p' | head -1)
    symbolic="${symbolic%%;*}"
    version=$(printf '%s\\n' "$manifest" | sed -n 's/^Bundle-Version: //p' | head -1)
    if [[ "$symbolic" == "$PLUGIN_NAME" ]]; then
        [[ "$version" == "${IDEMPIERE_VERSION}.${BUILD_NUMBER}" ]] || {
            echo "ERROR: version del manifiesto inesperada: $version" >&2
            exit 1
        }
        if grep -q '^Fragment-Host:' <<< "$manifest"; then
            echo 'ERROR: com.cdsoftware.base no debe compilarse como fragmento OSGi' >&2
            exit 1
        fi
        MATCHES+=("$source_jar")
    fi
done

[[ ${#MATCHES[@]} -eq 1 ]] || {
    echo "ERROR: se esperaba exactamente un JAR de $PLUGIN_NAME; encontrados ${#MATCHES[@]}" >&2
    printf 'Candidato: %s\\n' "${candidates[@]}"
    exit 1
}

DEST="dist/${PLUGIN_NAME}-${IDEMPIERE_VERSION}.${BUILD_NUMBER}.jar"
cp -- "${MATCHES[0]}" "$DEST"
printf '%s\\n' "${IDEMPIERE_VERSION}.${BUILD_NUMBER}" > dist/bundle-version.txt
printf 'JAR para despliegue: %s\\n' "$DEST"
'''
                stash name: 'idempiere-base-plugin', includes: "dist/${env.PLUGIN_NAME}-${env.IDEMPIERE_VERSION}.${env.BUILD_NUMBER}.jar,dist/bundle-version.txt"
            }
            post {
                always {
                    script {
                        if (fileExists("${PLUGIN_NAME}.test/target/surefire-reports")) {
                            junit testResults: "${PLUGIN_NAME}.test/target/surefire-reports/*.xml", allowEmptyResults: false
                        } else {
                            echo 'Surefire reports were not produced because the build stopped before test execution.'
                        }
                    }
                }
                cleanup {
                    dir('target-platform') {
                        sh 'rm -rf target release ../dist ../${PLUGIN_NAME}/target ../${PLUGIN_NAME}.test/target'
                    }
                }
            }
        }

        stage('Prepare README') {
            agent {
                docker { image 'python:3.12-alpine' }
            }
            steps {
                sh '''python3 -m pip install --quiet --target .readme-lib Markdown==3.7
PYTHONPATH=.readme-lib python3 - <<'PYTHON'
from pathlib import Path
import markdown
body = markdown.markdown(Path('README.md').read_text(), extensions=['tables', 'fenced_code'])
Path('readme.html').write_text(f"""<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>com.cdsoftware.base</title>
<style>body{{background:#101522;color:#dae2f0;max-width:72rem;margin:auto;padding:2rem;font:16px/1.6 system-ui}}
h1,h2,h3,h4{{color:white}} a,code{{color:#9cd8ff}} pre,table{{display:block;overflow:auto;background:#1a2334}}
pre,th,td{{padding:1rem}} th,td{{border-bottom:1px solid #354259;text-align:left;vertical-align:top}}</style>
<main>{body}</main></html>""")
PYTHON'''
                stash name: 'base-readme', includes: 'readme.html'
            }
            post {
                always {
                    sh 'rm -rf .readme-lib readme.html'
                }
            }
        }

        // Publish only after compilation, test reporting, documentation and any
        // applicable deployment have succeeded. Never archive test fragments.
        stage('Publish Artifacts') {
            when {
                beforeAgent true
                expression { currentBuild.currentResult == 'SUCCESS' }
            }
            agent any
            steps {
                dir('publish-base') {
                    deleteDir()
                    unstash 'idempiere-base-plugin'
                    unstash 'base-readme'
                    sh '''#!/usr/bin/env bash
set -Eeuo pipefail
JAR="${PLUGIN_NAME}-${IDEMPIERE_VERSION}.${BUILD_NUMBER}.jar"
test -s readme.html
test -s "dist/$JAR"
(cd dist && sha256sum "$JAR" > SHA256SUMS && sha256sum -c SHA256SUMS)
'''
                    publishHTML([allowMissing: false, alwaysLinkToLastBuild: true, keepAll: false,
                        reportDir: '.', reportFiles: 'readme.html', includes: 'readme.html', reportName: 'Project README'])
                    archiveArtifacts(
                        artifacts: "dist/${env.PLUGIN_NAME}-${env.IDEMPIERE_VERSION}.${env.BUILD_NUMBER}.jar,dist/SHA256SUMS,readme.html",
                        fingerprint: true,
                        allowEmptyArchive: false,
                        onlyIfSuccessful: true
                    )
                }
            }
            post {
                always {
                    dir('publish-base') {
                        deleteDir()
                    }
                }
            }
        }
    }
}
