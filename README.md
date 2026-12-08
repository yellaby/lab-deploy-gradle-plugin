# Yechan Lab Deploy Gradle Plugin

Kotlin으로 작성한 Spring Boot 배포 플러그인이다. 적용한 프로젝트에서 `bootJar`가 성공하면 Jib이 OCI 레지스트리에 이미지를 올린다. 플러그인은 레지스트리가 반환한 digest를 Git의 Kustomize 패치에 기록한다.

- 루트 모듈의 Gradle 어댑터가 Spring Boot 및 Jib 태스크를 연결한다.
- `:service`는 digest 검증과 매니페스트 변경 계약을 정의한다.
- `:infrastructure:git`은 매니페스트를 읽고 Git에 기록한다. 배포 중 같은 이미지 패치가 바뀌면 업데이트를 중단한다.

## GitHub Packages

`v0.1.1`과 같은 태그를 푸시하면 GitHub Actions가 테스트를 통과한 버전을 Maven 레지스트리에 게시한다. 플러그인 ID는 `io.github.yeachan05.lab-deploy-gradle-plugin`이며, Maven 좌표는 `io.github.yeachan05:lab-deploy-gradle-plugin:<version>`이다. `v0.1.0`에서 업데이트할 때는 사용하는 방식에 맞춰 플러그인 ID나 Maven 좌표를 바꾼다.

Maven 레지스트리 주소는 `https://maven.pkg.github.com/yellaby/lab-deploy-gradle-plugin`이다. 소비하는 빌드는 패키지 읽기 권한이 있는 자격 증명과 고정 버전을 사용한다. 배포 설정에서만 앱 프로젝트에 플러그인을 적용하려면 Gradle init script의 `initscript`에서 Maven 의존성을 받아 `YechanLabDeployPlugin` 클래스를 적용한다.

적용한 프로젝트에서는 `assemble`이나 `build`가 `bootJar`를 실행할 때도 이미지가 게시된다. 배포 설정에서만 플러그인을 주입하고 이미지 대상, Git 저장소, 브랜치, 패치 경로, Deployment와 컨테이너 이름을 `yechanLabDeploy` 확장에 지정한다.

로컬 검증은 `./gradlew test publishAllPublicationsToInstallerRepository`로 실행한다. Maven 테스트 산출물은 `build/installer-repository`에 생성된다.
