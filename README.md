# XRZAO｜180°互动影游空间编排工具

【PICO Space Program 参赛作品】

基于 Kotlin 与 PICO Spatial SDK 的空间创作工具，支持素材缩略图与大图预览、角色原体和变体、分镜提示词、剧情节点及分支编排、视频预览和独立3D道具交互。

## 构建

工程根目录即本目录。使用 JDK 17 或以上、Android SDK 35，运行：

    ./gradlew assembleRelease

Java/Kotlin 编译目标为 11。Gradle 8.13，AGP 8.13.2。release 不配置签名，由 Vibe Lab 统一签名。local.properties 为开发机 SDK 路径配置，不提交。

## 评审体验

进入游玩大厅可打开4个内置案例。切换创作模式，在最近项目打开《重生王府：命运择路》离线工程，查看角色、场景、道具、分镜、提示词及剧情分支。

内置图片、视频和玉佩、密诏、虎符GLB位于 app/src/main/assets/offline/，支持离线查看和播放。联网生成依赖 https://xrzao.hackparty.cn/ 的服务端配置与授权。服务端源码、服务密钥及评审授权不随客户端仓库提供。

## 当前验证范围

debug 构建与安装已通过。离线素材文件校验通过。完整手势、所有分支和真机体验仍需最终验收。AI生成结果需要内容检查，单眼素材与双眼素材按实际文件标识播放。
