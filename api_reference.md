# EchoID API Reference v5.0

本文档详细描述了 EchoID 服务的 API 接口规范。所有接口均基于 HTTP/JSON 协议。

## Base URL
*   **Production**: `https://api.echoid.com`
*   **Development**: `http://localhost:8000`

## 鉴权 (Authentication)
所有请求均需在 Body 中包含 `api_key` 字段（租户凭证）。

---

## 1. 初始化验证 (Init Verification)

启动验证流程，获取用于跳转 WhatsApp 的 Deep Link。此接口不需要用户手机号，手机号将在用户发送消息时自动绑定。

*   **Endpoint**: `POST /v1/init`
*   **Content-Type**: `application/json`

### 请求参数

| 字段             | 类型   | 必填   | 说明                                                                                                     |
| :--------------- | :----- | :----- | :------------------------------------------------------------------------------------------------------- |
| `api_key`        | string | **是** | 租户 API Key，用于鉴权和计费                                                                             |
| `app_name`       | string | **是** | App 名称，用于生成 WhatsApp 消息文案 (如 "您的 **EchoApp** 验证码是...")                                 |
| `code_challenge` | string | **是** | **安全校验参数**。防范中间人攻击。<br>**注意：如果您使用 EchoID SDK，此参数由 SDK 自动生成，无需关注。** |
| `package_name`   | string | 否     | Android 包名 (可选，用于未来深度链接校验)                                                                |

> **注意**: `phone` 字段已移除。App 端无需预先收集用户手机号。

### 响应参数

| 字段        | 类型   | 说明                                                                                        |
| :---------- | :----- | :------------------------------------------------------------------------------------------ |
| `deep_link` | string | 登录跳转链接 (如 `https://api.echoid.com/v1/go/...`)，客户端应直接打开此链接以唤起 WhatsApp |

### 示例

**Request**:
```json
{
  "api_key": "tenant_12345",
  "app_name": "MyCoolApp",
  "code_challenge": "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
  "package_name": "com.example.app"
}
```

**Response**:
```json
{
  "deep_link": "https://api.echoid.com/v1/go/LOGIN-82910"
}
```

---

## 2. 验证结果 (Verify OTP)

用户在 WhatsApp 点击链接并返回 App 后，App 提交 OTP 和安全凭证以完成登录。

*   **Endpoint**: `POST /v1/verify`
*   **Content-Type**: `application/json`

### 请求参数

| 字段            | 类型   | 必填   | 说明                                                                                                               |
| :-------------- | :----- | :----- | :----------------------------------------------------------------------------------------------------------------- |
| `token`         | string | **是** | 从 Deep Link 中解析出的 Token (如 `LOGIN-82910`)                                                                   |
| `otp`           | string | **是** | 用户点击短链后，App 截获的 OTP 验证码                                                                              |
| `code_verifier` | string | **是** | **安全校验参数**。必须与 Init 时的参数匹配。<br>**注意：如果您使用 EchoID SDK，此参数由 SDK 自动生成，无需关注。** |

### 响应参数

| 字段     | 类型   | 说明                                                              |
| :------- | :----- | :---------------------------------------------------------------- |
| `status` | string | 固定为 "verified"                                                 |
| `wa_id`  | string | 用户的 WhatsApp ID (即手机号，格式如 `5215551234@s.whatsapp.net`) |

### 示例

**Request**:
```json
{
  "token": "LOGIN-82910",
  "otp": "1234",
  "code_verifier": "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
}
```

**Response (Success)**:
```json
{
  "status": "verified",
  "wa_id": "5215551234567@s.whatsapp.net"
}
```

**Response (Error - Invalid OTP)**:
```json
{
  "detail": "Invalid OTP"
}
```

**Response (Error - Failed)**:
```json
{
  "detail": "Validation Failed"
}
```

---

## 3. Webhook (Internal)

此接口仅供 WhatsApp (EchoB) 服务调用，开发者无需关注。

*   **Endpoint**: `POST /webhook/echob`
*   **功能**: 接收 WhatsApp 消息，处理 Token 绑定、防篡改校验、下发 OTP。

---

## 4. 错误码 (Status Codes)

| HTTP Code | 说明                 | 可能原因                                |
| :-------- | :------------------- | :-------------------------------------- |
| 200       | OK                   | 请求成功                                |
| 400       | Bad Request          | 参数缺失、OTP 错误、Token 无效          |
| 402       | Insufficient Balance | 租户余额不足                            |
| 403       | Forbidden            | API Key 无效、PKCE 校验失败             |
| 429       | Too Many Requests    | 请求过于频繁 (Init 限流或 Webhook 限流) |
| 500       | Server Error         | 服务器内部错误                          |
