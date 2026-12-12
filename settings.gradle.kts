pluginManagement {
    repositories {
        // ---------- 国内镜像优先（阿里云） ----------
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        // 腾讯云 Maven mirror as a fallback for artifacts not synced by Aliyun.
        maven { url = uri("https://mirrors.cloud.tencent.com/repository/maven/") }
        // ---------- 第三方 SDK 仓库（无国内镜像） ----------
        maven {
            url = uri("https://storage.zego.im/maven")
            content { includeGroup("im.zego") }
        }
        maven { url = uri("https://download.agora.io/maven/") }
        maven {
            url = uri("https://www.jitpack.io")
            content { includeGroupByRegex("com\\.github.*") }
        }
        // ---------- 官方源兜底 ----------
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // ---------- 国内镜像优先（阿里云） ----------
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        // 腾讯云 Maven mirror as a fallback for artifacts not synced by Aliyun.
        maven { url = uri("https://mirrors.cloud.tencent.com/repository/maven/") }
        // ---------- 第三方 SDK 仓库（无国内镜像） ----------
        maven {
            url = uri("https://storage.zego.im/maven")
            content { includeGroup("im.zego") }
        }
        maven {
            url = uri("https://download.agora.io/maven/")
            content { includeGroupByRegex("io\\.agora.*") }
        }
        maven {
            url = uri("https://www.jitpack.io")
            content { includeGroupByRegex("com\\.github.*") }
        }
        // ---------- 官方源兜底 ----------
        google()
        mavenCentral()
    }
}

rootProject.name = "RemoteControl"
include(":app")
include(":accessibilityCore")
include(":accessibilityBase")
include(":autoclick")
include(":communication-api")
include(":communication-zego")
include(":communication-agora")
