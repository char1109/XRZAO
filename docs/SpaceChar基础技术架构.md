# SpaceChar 基础技术架构与交互接入

## 定位与实现边界

SpaceChar 是 PICO OS6 上的空间 XR 互动影游编排 AI 工具。生成的主要环境是180°/360°单眼全景影像；空间卡牌和可选道具是独立三维交互元素，不宣称视频环境可自由行走。本框架基于现有 Spatial SDK 6.1.9。保持原包名和本机数据键，避免品牌迁移丢失草稿。

本次新增可编译的领域模型、交互控制器、SDK位置绑定、生成网关契约与测试。尚未将卡牌画布接入主界面；没有把API契约、拖拽适配或连线渲染标记为已完成。

## 分层

1. PHP生成服务：鉴权、参考图上传、策划、图片/视频/音频任务、供应商密钥、预算与任务恢复。
2. Repository：项目JSON、素材缓存、任务ID、版本号与幂等请求；服务端为云任务事实来源。
3. Domain：SpaceProject、SpaceCard、StoryEdge、SpaceGraph；不依赖SDK或网络。
4. Editor ViewModel：当前项目、选择、撤销重做、保存队列、生成状态、预览快照。拖动帧更新与磁盘写入分开，松手后保存。
5. Spatial renderer：Stage中的AttachmentPanel卡牌、连接端口、连线实体、选择反馈；按card ID复用实体。
6. Preview：校验项目并创建不可变Story快照，交给现有StorySession/StoryVideo；退出恢复工作台与位置。

## 容器策略

Shared Space：项目浏览、想法输入和轻量任务窗口，可与其他应用共存。
Full Space Stage：完整空间卡牌工作台，提供可控的三维编排空间；预览在同一Stage内切换编辑实体可见性与视频实体。
后续若要求多个可独立移动的系统窗口，需增加WindowContainer；Stage里的多个AttachmentPanel不等同于多应用共享空间或独立系统窗口。

## Space Cards

- BRIEF：原始想法与修改要求。
- REFERENCE：人物/场景参考资源。
- SCENE：分镜影像及其剧情输出端口。
- 本轮StoryEdge仅表示剧情跳转；素材依赖和智能体执行依赖使用独立关系类型，不能混作剧情边。
- 首版允许每个非结局场景有2或3个选项，保持现有播放器契约；单出口自动继续需要另加明确规则，不能伪装成选择。

## 抓取与拖拽

卡牌的移动只从标题拖拽把手开始，内容按钮、输入框和端口不触发移动。按住手柄选择键或系统识别的捏合进入拖动，释放提交，丢失追踪/取消恢复原位置。初版单一抓取者，双手同时争用需拒绝第二次抓取。

领域控制器接口：

```kotlin
val interactions = CardInteractionController({ project }, { project = it })
interactions.beginGrab(cardId)
interactions.move(stagePositionInMeters)
interactions.endGrab(cancel = false)
```

SDK输入适配依据：官方ability-gestures.md中的detectSpatialDragGesture、TargetEntity.hit(entity)，用户交互实体需要CollisionComponent和InteractableComponent。碰撞范围必须贴合拖拽把手/端口，不要使用巨大的全卡牌碰撞体拦截子控件。

dragAmount可能是像素，不能直接作为米写入TransformComponent。适配器必须用实际物理长度转换及参考坐标转换得到Stage米制坐标，并处理UI向下Y与空间向上Y的区别。每种识别器使用独立pointerInput。开始/结束/取消事件需对照6.1.9实际SDK验证，不能猜造回调签名。手柄射线与手势识别统一发送上述领域操作。

SpaceCardBinding.place已提供TransformComponent位置映射。旋转、缩放、两手操作、近距防穿头边界在适配层后续加入。

## 连线

从输出端口激活：beginLink(source)。移动期间只绘制临时线，不改项目。命中目标输入端口后：completeLink(target,label)。点击空白或取消：cancelLink()。
正式线由StoryEdge生成，端点来自两端卡牌Transform转换后的端口位置；卡牌移动时更新线。推荐三次贝塞尔曲线并复用网格资源，不每帧重建整个场景。确认连接失败时显示领域校验错误，保留草稿。删除卡牌通过SpaceGraph.remove同步清理连线与开场引用。

## AI任务与并发

SpaceGenerationGateway定义submit/status/cancel契约，不包含可用后端实现。提交携带projectId、revision和幂等键；参考图上传后使用assetId，不发送本机content URI。结果必须比对sourceRevision，旧任务结果进入候选素材，不能覆盖用户的新修改。

计划 → 分支校验 → 图片 → 首帧检查 → 视频/声音 → 媒体检查 → 可预览。独立场景可有界并行；同场景视频依赖已确认图片。失败重试复用供应商任务ID，不盲目重复扣费。

实时预览指已有图像、视频、选项和连线即时更新。AI重新生成视频仍为异步任务，不承诺实时生成。图片可作静态沉浸预览，视频缺失时不能冒充完整可播放作品。

## 接入顺序

1. 将现有本地草稿迁移为带schemaVersion的SpaceProject，提供可逆迁移和备份。
2. 渲染三张静态卡牌，验证世界坐标、点击、拖动、取消和保存恢复。
3. 接入端口连线及曲线渲染，显示可达性/素材缺失错误。
4. 通过SpaceGraph.preview创建快照，进入现有播放器，退出恢复编辑。
5. 实现网关与后台鉴权，接入真实方案与素材，最后加撤销重做、独立多窗口和3D道具。

验收：拖动不误触按钮；移动后连线端点一致；取消不改变位置；断网不丢项目；旧生成结果不覆盖新编辑；缺素材不能进入视频预览；180/360投影与素材一致；连续30分钟编辑/预览无崩溃和数据丢失。
