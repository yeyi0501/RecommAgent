# 🧠 多维 AI 智能推荐系统

这是一个基于 React 构建的现代化 AI Agent 系统前端项目。该系统通过问卷交互构建用户的“数字孪生”画像，利用多 Agent 集群协作，为用户提供个性化的商品（电商）与视频（Bilibili）推荐服务。

## ✨ 核心功能

### 1. 🔐 身份认证体系

* **用户注册与登录**：完整的用户身份验证流程。
* **JWT 鉴权**：基于 JSON Web Token 的安全状态管理。
* **沉浸式 UI**：酷炫的深色模式与磨砂玻璃质感设计。

### 2. 📝 智能画像构建

* **交互式问卷**：内置多维度心理与消费习惯测试（`src/data/questions.js`），即使后端题库不可用也有兜底方案。
* **多轮对话迭代**：支持对 AI 生成的画像进行反馈，通过多轮对话（Round 1, Round 2...）不断修正画像准确度。
* **A/B Test 模型展示**：AI 会生成多个画像候选（Model A / Model B），直观展示 深度洞察 和 关键权重因子，供用户选择最符合的一项。

### 3. 🔍 多模态推荐引擎 

* **混合搜索**：支持 **文本** + **图片上传** 的多模态搜索方式，满足复杂场景需求。
* **异步任务处理**：采用轮询机制（Polling）实时获取后端 Agent 集群的处理状态，并在 UI 上展示实时进度。
* **智能澄清**：当 AI 无法明确需求时（状态 `NEEDS_CLARIFICATION`），会自动发起反问，请求用户补充信息。
* **双向反馈**：支持对推荐结果进行“点赞”或“点踩”，数据回流至后端以持续优化推荐模型。

### 4. 📊 个人数字档案 

* **画像版本管理**：查看历史生成的画像版本，支持在不同画像（如“激进型”或“保守型”）之间一键切换。
* **搜索历史记录**：自动记录用户的搜索行为及 AI 的响应结果，方便回溯。
* **消息通知**：实时轮询未读消息数，支持红点提醒。

## 🛠 技术栈

* **核心框架**: [React 18](https://react.dev/ "null")
* **构建工具**: [Vite](https://vitejs.dev/ "null")
* **样式方案**: [Tailwind CSS](https://tailwindcss.com/ "null") (原子化 CSS，高效开发)
* **动画库**: [Framer Motion](https://www.framer.com/motion/ "null") (负责所有平滑的页面切换、加载与交互动画)
* **图标库**: [Lucide React](https://lucide.dev/ "null") (统一且美观的 SVG 图标)
* **HTTP 请求**: 原生 Fetch API (轻量级，无额外依赖)

## 📂 项目目录结构

```
src/
├── api/
│   └── config.js            # API 基础路径配置 (Auth v2, Core v3)
├── components/
│   └── LoadingOverlay.jsx   # 全局加载动画组件
├── data/
│   └── questions.js         # 前端预置兜底问卷题库
├── views/
│   ├── AuthView.jsx         # 登录/注册页面
│   ├── WelcomeView.jsx      # 欢迎页 & 画像评测入口
│   ├── QuestionnaireView.jsx# 问卷答题页面 (动画过渡)
│   ├── ProfileCandidateView.jsx # 画像候选展示 & 确认页 (A/B Test)
│   ├── ProfileView.jsx      # 画像详情展示页 (权重可视化)
│   ├── RecommendView.jsx    # 核心推荐/搜索交互页 (多模态)
│   └── DashboardView.jsx    # 个人中心 & 历史记录
├── App.jsx                  # 主应用入口 (基于 State 的路由与全局状态管理)
├── main.jsx                 # React 渲染入口
└── index.css                # Tailwind 全局样式配置
```

## 🚀 快速开始

### 1. 环境准备

确保你的本地环境已安装 [Node.js](https://nodejs.org/ "null") (建议 v20+)。

### 2. 安装依赖

```
npm install
# 或者
yarn install
```

### 3. 配置后端地址

打开 `src/api/config.js`，确保后端服务地址配置正确：

```
// 默认配置
// Auth 服务地址
export const AUTH_BASE = "http://localhost:8080/api/v2/auth";
// 核心业务 Agent 服务地址
export const API_BASE = "http://localhost:8080/api/v3";
```

### 4. 启动开发服务器

```
npm run dev
```

项目默认运行在 `http://localhost:5173`。

## 🔌 后端接口依赖

本项目作为 Agent 系统的前端，强依赖后端 Java/Spring Boot 服务：

* **User Service**: `/api/v2/auth` (登录注册), `/api/v3/user` (未读消息, 历史记录)
* **Profile Service**: `/api/v3/profile` (画像生成, 历史查询, 选择激活)
* **Search/Agent Service**: `/api/v3/search` (提交任务), `/api/v3/task/status` (任务轮询), `/api/v3/feedback` (结果反馈)

## 🎨 特色交互与设计

* **单页应用体验 (SPA)**：`App.jsx` 使用状态 (`view`) 控制页面流转，配合 `AnimatePresence` 实现页面间丝滑的淡入淡出效果。
* **自适应布局**：基于 Tailwind 的响应式设计，完美适配移动端与桌面端。
* **错误处理与引导**：
  * 登录失败会有明确提示。
  * 搜索无结果时引导用户换词。
  * 后端需要澄清时，前端自动渲染对话框。
