# Lab Deploy Gradle Plugin

Kotlin으로 작성한 Spring Boot 배포 플러그인이다. `./gradlew deploy`를 실행하면 Spring Boot JAR를 빌드하고 Jib으로 OCI 레지스트리에 이미지를 올린다. 플러그인은 레지스트리가 반환한 digest를 Git의 Kustomize 패치에 기록한다.

- `:application` 모듈의 Gradle 어댑터가 Spring Boot 및 Jib 태스크를 연결한다.
- `:service`는 digest를 검증하고 매니페스트 변경을 요청한다.
- `:infrastructure`는 매니페스트를 읽고 갱신하는 `ImageManifest` 인터페이스를 정의한다.
- `:container-registry-git`은 `ImageManifest`를 구현해 매니페스트를 Git에서 읽고 기록한다. 배포 중 같은 이미지 패치가 바뀌면 업데이트를 중단한다.

## GitHub Packages

`v0.2.0`과 같은 태그를 푸시하면 GitHub Actions가 테스트를 통과한 버전을 Maven 레지스트리에 게시한다. 플러그인 ID는 `dev.labdeploy.deploy`이며, Maven 좌표는 `dev.labdeploy:application:<version>`이다.

게시할 때는 `GITHUB_REPOSITORY` 환경 변수(소유자/저장소)로 대상 저장소를 지정한다. 이 프로젝트의 Maven 레지스트리 주소는 `https://maven.pkg.github.com/yellaby/lab-deploy-gradle-plugin`이다. 소비하는 빌드는 패키지 읽기 권한이 있는 자격 증명과 고정 버전을 사용한다. 배포 설정에서만 앱 프로젝트에 플러그인을 적용하려면 Gradle init script의 `initscript`에서 Maven 의존성을 받아 `LabDeployPlugin` 클래스를 적용한다.

`bootJar`, `assemble`, `build`는 기존 빌드만 실행한다. 배포를 실행하는 환경에서 플러그인을 적용하고 이미지 대상, Git 저장소, 브랜치, 패치 경로, Deployment와 컨테이너 이름을 `labDeploy` 확장에 지정한다.

저장소 루트에서 `sdk env install`로 Corretto 25를 설치하고 `sdk env`로 활성화한다. Gradle Wrapper는 9.9.3을 사용하며 플러그인 바이트코드는 Java 17을 대상으로 빌드한다.

로컬 검증은 `./gradlew test publishAllPublicationsToInstallerRepository`로 실행한다. Maven 테스트 산출물은 `build/installer-repository`에 생성된다.
