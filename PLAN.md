# PLAN.md

建设规划：做什么、按什么顺序做。项目定位和启动方式见 [README.md](README.md)，代码现状和改动规则见 [AGENTS.md](AGENTS.md)。

接口路径、事件协议、目录约定都是拟定稿，开发前评审后固化。有外部接入方之后，已发布接口只做向后兼容的追加（加事件类型、加字段），破坏性变更升 /v2。

## 目标

把一个病种在基层所需的判断规则、操作步骤、协作动作封装成病种包，用少量粗粒度接口提供给任意问诊平台，医生接诊时拿到带出处的实时辅助。

四条验收线：医生愿意用（试点采纳率）；依据可核验；第三方仅凭文档半天联调通；新增病种不改核心代码。

## 范围

做：病种包；知识库（从入库到出处）；问诊前、中、后的辅助任务；接入（租户鉴权、能力发现、事件协议、联调）；审计、评测、监控；演示前端。

不做：问诊平台本身（IM、音视频、挂号、支付、处方流转、药品配送）；全科通用问答；自动诊断、自动生成处方；HIS / EMR / LIS 建设（只做对接所需的最小数据交换）。

## 架构

分层图见 README。编排层一次调用的流程：组装上下文 → 任务路由 → 检索 → 规则引擎 → 生成 → 引用与安全校验 → 输出事件与审计。

几个取舍：

- 能用规则算的不交给模型。分级分层、红旗征、随访频率走规则引擎，模型只负责理解和表达。
- 编排用显式 Java 流程加受控工具调用，不让模型自主规划多步动作。医疗场景里可预测、可审计比"智能"重要。
- 任务类型作为参数而不是新接口，能力扩展不增加接口数。
- 病种差异全部进病种包，编排层不写病种分支。
- 只传辅助所需的最少患者信息，身份标识不进本系统。

## 接口

约定：基础路径 `/v1`，UTF-8 JSON，时间 ISO 8601；鉴权用 `X-Api-Key`；辅助接口只提供 SSE，接入方须忽略未知事件、未知字段和注释行心跳；每次调用带 `request_id`，贯穿日志和审计；SSE 建连后出错用 `event: error` 下发。加接口须先评审，说明现有接口为什么不够。

| 方法 | 路径 | 用途 |
|---|---|---|
| POST | /v1/assist/stream | 问诊辅助（SSE），核心入口 |
| POST | /v1/assist/feedback | 回传医生对建议的采纳 / 修改 |
| POST | /v1/knowledge/documents | 上传知识文档 |
| GET | /v1/knowledge/documents | 文档列表与处理状态 |
| DELETE | /v1/knowledge/documents/{id} | 删除文档及其索引 |
| GET | /v1/diseases | 可用病种、版本、任务类型 |
| GET | /v1/health | 健康检查 |

### POST /v1/assist/stream

task 取值：

| task | 产出 |
|---|---|
| auto | 按问诊进展自动选（默认） |
| question_list | 还需要问什么 |
| assessment | 评估与分层线索 |
| red_flag | 红旗征与转诊提醒 |
| plan | 处置线索：检查检验、非药物、用药参考 |
| follow_up | 随访计划 |
| collaboration | 协作动作：转诊、家医签约、档案回写 |
| patient_edu | 患教内容草稿 |
| record_draft | 病历要点草稿 |

请求示例（数据虚构）：

```json
{
  "request_id": "req-7f3a",
  "consultation_id": "c-20261126-001",
  "disease": "htn",
  "task": "auto",
  "patient": {
    "age": 62,
    "sex": "F",
    "chief_complaint": "头晕一周，自测血压偏高",
    "history": ["高血压 5 年"],
    "medication": ["（现用药物）"],
    "vitals": { "bp": "165/100", "hr": 78 }
  },
  "messages": [
    { "role": "patient", "content": "最近早上起来头晕，量了血压 165/100", "at": "2026-11-26T09:00:10+08:00" },
    { "role": "doctor", "content": "降压药最近按时吃吗？", "at": "2026-11-26T09:00:40+08:00" }
  ]
}
```

patient 只传最小信息集，不传姓名、身份证号、住址、电话。

事件协议：

| 事件 | data | 说明 |
|---|---|---|
| status | `{"stage":"retrieving"}` | received / retrieving / reasoning / finalizing |
| citation | 出处：文档、版本、章节、页码、片段 | 先于引用它的建议下发 |
| suggestion | 一条完整建议 | 字段见下 |
| delta | `{"suggestion_id","text"}` | 建议正文增量，可选，打字机效果 |
| done | `{"suggestion_count","usage","latency_ms"}` | 正常结束 |
| error | `{"code","message","request_id"}` | 异常结束 |
| 注释行 | `: ping` | 约 15 秒一次心跳，忽略 |

suggestion 的字段：`id`、`type`、`severity`、`text`、`citations`。type 取 `question` / `assessment` / `red_flag` / `plan` / `follow_up` / `collaboration` / `patient_edu` / `record_draft`；severity 取 `info` / `warning` / `critical`，red_flag 必填。text 里的引用写成 `[c1]`，必须对应前面下发过的 citation，对不上就是实现 bug。

响应示例：

```text
event: status
data: {"stage":"retrieving"}

event: citation
data: {"id":"c1","title":"<指南名称>","version":"<版本>","section":"<章节>","page":12,"snippet":"<原文片段>"}

event: suggestion
data: {"id":"s1","type":"question","severity":"info","text":"还需确认：近期是否规律服药、家庭自测血压情况、有无伴随症状[c1]","citations":["c1"]}

event: done
data: {"suggestion_count":1,"usage":{"input_tokens":1840,"output_tokens":96},"latency_ms":2140}
```

鉴权与租户（细节见 [docs/auth-design.md](docs/auth-design.md)）：

- `/v1/**` 用 `X-Api-Key`。key 形如 `pp_<kid>_<secret>`，服务端只存 SHA-256，明文只在发放时返回一次。一个租户可持多把 key，用于轮换和按接入系统分离；吊销即时生效。
- key 带 scope，拦截器按路径检查；没登记 scope 的 `/v1` 路径默认 403。登记在 `ApiScope.ROUTES`，新增接口时同步加一行。

| scope | 接口 |
|---|---|
| assist | POST /v1/assist/stream |
| feedback | POST /v1/assist/feedback |
| knowledge:read | GET /v1/knowledge/documents |
| knowledge:write | POST、DELETE /v1/knowledge/documents |
| 无需 scope | GET /v1/diseases、/v1/health |

- 租户和 key 由管理端接口发放（见下方「管理端接口」）。仓库现有的 JWT 登录给演示前端和管理端用，不用于对外接入。
- 知识检索强制带 `tenant_id` 过滤（全局基础库 + 租户专有库）；病种包按租户启用列表加载；按租户限流。这几项随 M1、M3 落地。

错误码：

所有接口（对外 /v1 + 管理端 + 演示前端）统一响应信封 `{"code", "message", "data", "traceId", "timestamp"}`，HTTP 状态码恒为 200，业务结果只看 `code`；SSE 流式接口除外。已实现的基础 code：

| code | 场景 |
|---|---|
| OK | 成功 |
| INVALID_ARGUMENT | 参数缺失、格式错误、请求体解析失败 |
| UNAUTHORIZED | 凭证缺失或无效（JWT / API Key） |
| FORBIDDEN | scope 不足、租户停用、接口未开放、无权限 |
| NOT_FOUND | 资源不存在、接口路径不存在 |
| CONFLICT | 数据冲突（唯一约束） |
| METHOD_NOT_ALLOWED | 请求方法不支持 |
| INTERNAL_ERROR | 未预期异常兜底 |

以下业务 code 随对应里程碑落地时加入 `ErrorCode` 枚举：

| code | 场景 |
|---|---|
| DISEASE_NOT_ENABLED | 租户未启用该病种 |
| DOCUMENT_TOO_LARGE | 文档超大小限制 |
| UNSUPPORTED_DOCUMENT | 格式不支持或解析失败 |
| RATE_LIMITED | 超出租户限流 |
| MODEL_UNAVAILABLE / TIMEOUT | 模型服务异常 / 生成超时 |

### 管理端接口

7 个对外接口里没有租户管理入口，而发凭证是对外接入的前置条件，所以单列一组。鉴权是 JWT 加 ADMIN 角色（`users.role`），错误响应统一 Result 信封（见上方错误码）。

| 方法 | 路径 | 用途 |
|---|---|---|
| POST | /admin/tenants | 建租户 |
| GET | /admin/tenants | 租户列表，含 key 元数据，不含密钥 |
| PATCH | /admin/tenants/{id} | 停用 / 启用租户，status 取 active / suspended |
| POST | /admin/tenants/{id}/keys | 发 key，scopes 取值见上表；响应里唯一一次返回明文 apiKey |
| DELETE | /admin/tenants/{id}/keys/{keyId} | 吊销，重复吊销幂等 |

## 病种包

每个病种一个包，编排层只认包提供的接口。包里放：

- 元信息：病种编码、版本、状态
- 规则：分级分层、红旗征、转诊指征、随访频率，声明式（JSON / YAML），由规则引擎执行
- 流程：问诊要素清单、随访表单、转诊标准
- 协作动作：转诊、家医签约、档案回写
- 提示词：各任务的 system prompt
- 评测集：金标准病例

目录约定：

```text
src/main/resources/disease-packs/htn/v1/
├── pack.json         # 元信息、启用的任务、规则与流程引用
├── prompts/          # 各任务的提示词
├── rules/            # 分级分层、红旗征、转诊指征、随访频率
├── flows/            # 问诊要素清单、随访表单、转诊标准
└── eval/             # 评测病例集
```

知识文档本身在知识库里，包只引用文档集标识。

首个病种建议用高血压：基层患病人数和问诊量最大；血压分级、风险分层这些规则结构化程度高，适合规则引擎；公卫随访规范成熟，全流程闭环容易做完整。第二个用慢性肾脏病，检验"换病种不改核心"；心脑血管涉及急症处置，放后面。待确认。

## 知识库

入库规范，知识库质量决定产品上限：

- 来源限白名单：国家级指南和规范、学会指南共识、药品说明书、医保目录、接入方的院内规范、审核过的患教材料
- 必填元数据：病种、文档类型、标题、发布机构、版本、生效状态
- 支持 PDF / DOCX / Markdown / TXT，扫描件先 OCR；按标题层级切，单切片约 300–800 tokens，保留章节路径和页码
- 检索强制按租户、病种、文档状态过滤；引用始终带版本
- 上传后是草稿，审核通过才参与检索，记录上传人和审核人
- 新版本发布后旧版本下线并重建索引

## 评测

每个病种包带 50–100 条临床专家审过的问诊病例，发版前自动回归，不过不发布：

| 指标 | 初版目标 |
|---|---|
| 检索命中率 | ≥ 90% |
| 引用可核验率 | ≥ 95% |
| 红旗征召回 | 不允许漏报，没达标就加规则兜底 |
| 无依据率 | 0 |
| P95 时延 | 首事件 < 2s，完整输出 < 15s |

数值是初版目标，建基线后校准；建议采纳率试点后再定。

## 合规

系统只出参考建议，诊断和处方由医师本人完成。《互联网诊疗监管细则（试行）》第二十一条要求"处方应由接诊医师本人开具，严禁使用人工智能等自动生成处方"（[国家卫健委原文](https://www.nhc.gov.cn/yzygj/c100068/202203/2072f0e8988249e59d942e1b2a933916.shtml)），所以产品和接口层面都不做处方生成。

患者数据只传辅助所需的最小集合，身份标识不进系统，日志默认不记对话明文，按租户设留存期限。每条建议可回溯到检索片段、规则命中、提示词版本和模型版本。

上线前要评估辅助决策类软件是否涉及医疗器械软件注册，须结合专业法律意见，本文不下结论。

## 里程碑

| 阶段 | 内容 | 验收 |
|---|---|---|
| M0 工程基线（进行中） | 健康检查端点、CI、Testcontainers、错误响应统一、日志脱敏开关、密钥全外置 | CI 里 `./gradlew test` 通过；/v1/health 返回 200 |
| M1 知识库 | 向量索引迁 pgvector；中文 embedding；文档上传、解析、切片、元数据；按租户和病种过滤的检索；出处返回；文档状态机；3 个管理接口 | 上传一份 PDF 指南后，针对其中内容的提问能返回章节和页码；重启后索引还在；没命中时明说没有依据 |
| M2 问诊辅助核心 | 首个病种包；/v1/assist/stream 与事件协议；规则引擎；引用对齐；按问诊的会话记忆；审计日志；不调模型的 mock 联调模式 | 评测集上红旗征零漏报；每条建议带有效出处 |
| M3 接入与交付 | 租户隔离、限流；能力发现；接入文档和可运行示例；Dockerfile、docker-compose（租户、凭证与 scope 鉴权已提前落地） | 两个租户互相看不见对方知识库；外部开发者半天联调通；compose up 起全套环境 |
| M4 全流程 | 随访计划、家医签约提示、档案字段草稿、转诊建议、病历草稿、患教草稿、医保提示（规则按地区配置） | 问诊结束一次调用产出随访 + 档案 + 协作建议 |
| M5 质量与运营 | 评测回归流水线；反馈与采纳率统计；监控时延、错误率、无依据率、成本；提示词与病种包版本管理 | 每次发版自动出评测报告；任一条线上建议能定位到检索片段和提示词版本 |
| M6 演示前端 | 问诊界面加医生侧栏，BFF 持有租户凭证 | 全部交互只走公开接口 |
| M7 第二个病种 | 慢性肾脏病包 | 不改编排层代码 |

## 待决策

| 事项 | 建议 |
|---|---|
| 首个病种 | 高血压，慢性肾脏做第二 |
| Embedding 选型 | 进程内中文模型（BGE 系）还是平台 API，先做中文医学文本对比评测再定 |
| 向量检索 | 先 pgvector，要混合检索再上 ES / OpenSearch |
| 规则引擎 | 规则量不大且要求可解释，自研轻量的 |
| 会话留存 | 默认每次由接入方带入；是否按问诊 ID 留存由租户策略定 |
| 患者侧能力 | v1 只做医生侧，患者侧（预问诊采集、患教推送）后续评估 |
| 租户粒度 | 以医院为主，区域平台算一个租户 |
| 租户定制病种包 | 第一版不允许，避免版本分叉 |
