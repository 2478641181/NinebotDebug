# GitHub publishing checklist

## Commit to the source repository

```text
.github/workflows/android.yml
.gitattributes
.gitignore
LICENSE
PUBLISHING.md
README.md
RELEASE_NOTES_*.md
THIRD_PARTY_NOTICES.md
build.gradle
settings.gradle
gradle.properties
gradlew
gradlew.bat
gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
app/build.gradle
app/proguard-rules.pro
app/src/main/AndroidManifest.xml
app/src/main/assets/README.md
app/src/main/java/**
app/src/main/res/**
```

## Do not commit

```text
app/src/main/assets/*.bin
*.apk
*.aab
local.properties
keystore.properties
*.jks
*.keystore
.gradle/
**/build/
hs_err_pid*.log
replay_pid*.log
captures/
```

## 固件策略

自 2.9.1 起仓库不再内置任何固件镜像：

- `app/src/main/assets/` 只保留 `README.md`；
- DIS / TFT / MCU 固件由用户在应用内通过系统文件选择器自备；
- 发布内容不包含厂商镜像，也不再维护推荐固件的 SHA-256 清单。

发布前检查：

```bash
git ls-files app/src/main/assets   # 应只有 README.md
./gradlew assembleDebug            # Android CI 也会跑这一步
```
