# Lab Deploy Gradle Plugin

Spring Boot 프로젝트에서 `./gradlew deploy`를 실행하면 Jib이 컨테이너 이미지를 게시하고 플러그인이 해당 이미지의 digest를 Git의 Kustomize 패치에 기록한다. 일반 `build`와 `bootJar`는 이미지를 게시하거나 Git을 변경하지 않는다.

## CI/CD 아키텍처

![GitHub Actions runs Gradle deploy. Jib pushes an image to GHCR and the plugin commits its digest to Git. Argo CD syncs the Deployment and Kubernetes pulls the image.](docs/ci-cd.png)

이 그림은 애플리케이션 저장소에서 플러그인을 사용하는 예시다. 이 저장소 자체의 GitHub Actions는 플러그인을 GitHub Packages에 게시한다.

1. 애플리케이션 CI가 테스트를 통과한 뒤 `deploy`를 호출한다. `bootJar`가 실행되고 `prepareLabImage`가 기존 이미지 패치의 내용을 읽는다.
2. Jib이 GHCR에 이미지를 올리면 플러그인이 `image` 값을 `저장소@sha256:…` 형식으로 고정한다. 빌드 중 같은 패치가 다른 내용으로 변경되면 덮어쓰지 않고 중단한다.
3. 플러그인이 Manifest 저장소에 변경을 푸시하면 역할이 끝난다. Argo CD가 Git과 클러스터를 동기화하고 Kubernetes가 지정된 이미지를 가져온다. 실제 배포 완료 여부는 Argo CD에서 확인한다.

## 사용 예시

아래는 Spring Boot 애플리케이션 `market-api`를 배포하는 Kotlin DSL 예시다. 공개 소스를 로컬 빌드에 포함하면 GitHub Packages 인증 없이 태스크 구성을 확인할 수 있다.

### 1. 플러그인 연결

애플리케이션 디렉터리에서 플러그인을 같은 상위 디렉터리에 복제한다.

```sh
git clone https://github.com/yellaby/lab-deploy-gradle-plugin.git ../lab-deploy-gradle-plugin
```

`settings.gradle.kts`의 기존 `pluginManagement` 블록에 `includeBuild`를 추가한다. 아래 예시는 Gradle 9.9.3과 Corretto 25에서 확인했다.

```kotlin
pluginManagement {
    includeBuild("../lab-deploy-gradle-plugin")
}
rootProject.name = "market-api"
```

`build.gradle.kts`에서 기존 Spring Boot 버전과 의존성은 유지하고 플러그인과 배포 설정을 추가한다. 아래의 예시 주소와 리소스 이름은 실제 환경에 맞게 바꾼다. 이미지 주소에는 태그나 digest를 붙이지 않는다.

```kotlin
plugins {
    java
    id("org.springframework.boot") version "4.0.3"
    id("dev.labdeploy.deploy")
}

labDeploy {
    imageRepository.set("ghcr.io/example/market-api")
    manifestRepository.set("git@github.com:example/market-manifests.git")
    manifestBranch.set("main")
    imagePatch.set("apps/market/image.yaml")
    deploymentName.set("backend")
    containerName.set("backend")
}
```

### 2. 이미지 패치 준비

Manifest 저장소의 `apps/market/image.yaml`을 아래 형식으로 만들고 Kustomize의 `patches`에 등록한다. 첫 줄의 관리 표시와 두 이름은 플러그인이 대상을 확인할 때 사용한다. 초기 이미지에는 현재 배포 중인 이미지를 지정한다.

```yaml
# Managed by homelab-deploy-gradle
apiVersion: apps/v1
kind: Deployment
metadata:
  name: backend
spec:
  template:
    spec:
      containers:
        - name: backend
          image: ghcr.io/example/market-api:initial
```

플러그인은 이 파일 전체를 다시 작성한다. 환경 변수, Secret 참조 등은 별도 패치나 기본 Deployment에 둔다.

### 3. 실행 및 확인

먼저 애플리케이션 루트에서 태스크 순서를 확인한다. 이 명령은 이미지를 게시하거나 Manifest를 변경하지 않는다.

```sh
./gradlew deploy --dry-run
# bootJar → prepareLabImage → jib → deploy
```

실제 배포 환경에는 Jib이 사용할 레지스트리 쓰기 권한, Manifest 브랜치에 푸시할 Git 인증과 커밋 작성자 정보가 필요하다. 인증 정보는 CI에서 제공한다.

```sh
./gradlew test
HOMELAB_SOURCE_REVISION="$(git rev-parse HEAD)" ./gradlew deploy
```

성공하면 로그의 `Argo CD desired image`에서 이미지 digest를, `Git deployment revision`에서 Manifest 커밋을 확인할 수 있다.

## 모듈 구성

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
