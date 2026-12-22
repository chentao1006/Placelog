# Placelog：本地生活事件识别实验（iOS）

识别引擎已接入 iOS 时间线；本命令行入口使用同一实现，不依赖 AI、网络、Xcode 工程编译或模拟器，不打开任何足迹数据库。需要可用的 Swift 工具链；编译产物只在临时目录。

在项目根目录运行：

```bash
bash ios/scripts/life-events/run.sh --fixtures
bash ios/scripts/life-events/run.sh --demo
bash ios/scripts/life-events/run.sh --example-input > /tmp/dfk-example-segments.json
bash ios/scripts/life-events/run.sh --input /tmp/dfk-example-segments.json
```

`--demo` 输出案例的事件和未分组原因，`--demo --en` 输出规则生成的英文标题（用户原有名称不翻译）。`--input` 只读取调用者明确提供的本地 JSON 快照，不会存储或上传数据。快照应是时间范围连续且只导出必要字段；不要分享包含个人足迹的 JSON。

## 输入和输出

JSON 是数组，每条记录至少包含 `id`（足迹或交通的稳定 UUID 字符串）、`kind`（`stay` / `transport`）、`start`、`end`（Unix 秒）。可选字段：

- 停留：`placeID`、`placeName`、`anchor`（调用方已经明确选定、有 placeID 的边界）；App 不按名称判定边界，而是传 `confirmedPlace`：同一个用户已保存或标记的地点 ID，至少在一次有效移动的前后出现，才成为往返边界候选。两次到访之间若已有明确边界，或有另一候选停留比两端各自都长，则这对到访不作为边界。仅标记通过判断的两次到访。其余停留字段包括 `activityName`、`activityConfirmed`、`auxiliary`。是否属于停车／换乘／等待由有证据的输入方决定；不能按“停得短”贴标签。
- 交通：现有 `TransportType.rawValue` 作为 `mode`、米为单位的 `distanceMeters`。若存在非观测或不可确认的距离，不传距离。
- `active` 仅由调用者在实时片段明确还在进行时设置；`reliable: false` 可标记已知的异常、推测或被忽略的片段，使其成为断点。
- 可选 `startCoordinate` 和 `endCoordinate`（`latitude` / `longitude`），只填观测端点。交通还可提供已标记的 `startStayBoundary` / `endStayBoundary`，只用于核对与相邻足迹的衔接，不作为 GPS 实测点或交通可靠性依据。可选 `recordedActivityCategory`、对应的 `recordedActivityTypeID` 与已匹配的 `photoAssetIDs`。不输入照片文件，不上传快照。

输出含开始／结束、成员 ID、起止锚点、主要地点（不明确时为空）、置信档位及理由；未入组来源逐项有原因。锚点停留本身不吞进外出事件。时间拆开计算：移动、停留、未观测，避免叠算。任何路段缺距离时总距离留空。精确重复记录去重，矛盾记录不硬拼。命令行引擎不会按午夜切段；App 当前按已有单日快照展示。阈值复用公开 Config.plist 的 `TRANSPORT_ADJACENCY_TOLERANCE`、`STAY_DURATION_THRESHOLD`、`TRANSPORT_MERGE_GAP_TOLERANCE`（秒）及 `GAP_FILL_RECONNECT_DISTANCE`（米）。允许地点连续的短空档，外出起止锚点与交通端点（优先使用已标记的停留边界）相符时不把锚点外侧空档算进去；重叠修正只影响识别快照。

## 数据边界与验证

当前持久化的 Footprint / TransportRecord 已有独立 ID 和起止时间；Place 有已保存地点和类别；ActivityType 支持自定义。TimelineMomentReader 已演示了后台读取历史快照的方向，但它解决的是过去／预测，不应改成第二套实时足迹状态机。现有 PersistentTimelineBuilder.fetchTimeline 的读取路径会触发跨日规范化和自动停留吸收，并可能调用 context.save；不能拿它作为历史识别的无写入入口。

App 接入使用既有只读时间线快照。自动标题按类型累计有效停留时长（不含交通、等待等附属停留）；同名类型合计且只显示一次，按时长从长到短组合，中文自动标题统一以「出行」结尾，无类型显示「出行」，进行中显示「出行中」；使用主类型的图标和颜色。时长相同按首次出现排序；无类型用通用标题。手动标题优先，未填时优先用手动选择的类型名。用户编辑标题、活动类型只写本机独立偏好，不改两个底层模型；优先按主足迹的稳定 ID 保存，无法确定主要足迹时用首个成员 ID。不跨库建立关系、不迁移核心足迹库。完整跨日展示和同步修改尚未实现。

离线验证使用模拟序列，包含整年回放及依据实际时间线形状重建、坐标为合成数据的往返案例。通过这类测试不代表达到真实精度或覆盖率指标。

长按活动可取消分组；这些记录会保留为原始行，不会再次自动拼回。长按足迹可多选同一天连续的记录，也可选择起止交通；中间的交通自动纳入，不跳过未选足迹。手动分组和取消状态保存在独立的本地版本化偏好中，不更改原足迹。

长按「拆成多个活动」，选择从哪些记录开始新活动。拆分一次保存，拆出的每段（即使只剩一条）仍是活动。

只在交通与相邻停留存在已保存且吻合的稳定边界时使用 `TRANSPORT_MAX_GAP_THRESHOLD`；仅凭 GPS 端点接近仍用原有较短的窗口。不补画路线。

手动合组允许时间重叠；摘要按时间并集计算，停留优先，同一秒不重复算作交通。自动识别可在已有稳定终点、且最后实测点不晚于相邻停留开始时排除交通空尾；较宽的近距离衔接须最终返回同一已确认地点。不会回写原始记录或补造路线。
