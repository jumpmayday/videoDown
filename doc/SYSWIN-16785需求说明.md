# 需求说明

需要从我方小程序点击跳转到第三方H5页面，第三方页面需要鉴权当前用户信息，要求返回地址，携带`token`，重定向地址`redirectUrl`，`openid`参数。

# 开发流程

## 业务流程

调用接口`1.1 获取access\_token接口`获取`access_token`，查询用户是否有第三方系统`openId`,如果没有，返回重定向地址，跳转第三方H5页面，调用`2.1 寓小二租客授权页`，让用户授权，授权成功后，重定向回我方页面，并在页面地址携带`code`,通过`code`调用接口`2.2 根据code获取租客auth-token`获取用户 `openId`,并保存`openId`.

通过`openId`调用接口`3.1 通过openid获取租客临时Token接口`获取`loginToken`,根据`3.2 寓小二租客端登陆页`接口文档拼接对应参数（需要注意，这个接口里面的`openId`并非前面接口返回的，而且我方系统自己的`openId`）

流程如下图：

![efbcc7ddec774dd2605aaf6bc5bc83a0](C:\Users\jump\Documents\xwechat_files\jumpmayday_de57\temp\RWTemp\2026-08\76a29c50494e138a8da854b2890f961a\efbcc7ddec774dd2605aaf6bc5bc83a0.png)



## 开发说明

1. 所有的代码都在`dev/2026/0815`分支开发，确认已经切换到对应分支，并获取最新代码

2. 在`roc-component-basedata` 服务`ExternalInterfaceEnum`枚举值新增单点登录认证厂商 寓小二 配置类型，配置参数

   ```
   {
   "appId":"appId",
   "appSecret":"appSecret",
   "url":"https://tapp.yuxiaor.com"
   }
   ```
3.  在`roc-component-usermanager`服务增加对应接口

4. 第三方`openID`存放在`t_user_manager`表，新增对应字段

5. 最终重定向`redirectUrl`地址类型`https://tapp.yuxiaor.com/aster/contract_list?c=821118`，前端会传递不一样的`aster/contract_list?c=821118`、`aster/bill_list?c=821118`、`aster/device_index?c=821118`等类似参数，后端拼接好



# 接口文档

### 使用前提示

1.  接口所有的返回参数均为json格式。

2.  接口所有的PUT、POST请求的请求参数均为json格式。

3.  接口所有的返回参数在后期都有可能新增字段，请注意做好兼容。

4.  接口所有的返回参数格式为：{"errorCode": "0","message": "","data": null}。当errorCode=0时则正常，否则异常，当接口异常时，message即为错误描述信息。

5.  登录成功获取到access\_token后，在请求后续接口时，均需要在请求头带上access\_token。请求头的key为access-token，value则为下发的access\_token值。

## 1.获取应用token

### 1.1 获取access\_token接口(GET：https://www.yuxiaor.com/open/v1/oauth2/access-token)

获取接口访问权限access\_token。默认有效期1天

*   请求参数：

| name      | type   | required | description          |
| --------- | ------ | -------- | -------------------- |
| appId     | String | Y        | appId,寓小二下发     |
| appSecret | String | Y        | appSecret,寓小二下发 |

*   返回参数：

| name          | type   | required | description   |
| ------------- | ------ | -------- | ------------- |
| access\_token | String | Y        | 访问接口token |
| expires\_in   | Int    | Y        | token有效期   |

返回样例：

```json
{
    "errorCode": 0,
    "message": "",
    "data":{
        "access_token":"ed1648a7c87a44acb1e3fb86450a4aee",
        "expires_in": 7200
    }
}
```

## 2.租客授权
### 2.1 寓小二租客授权页(GET：https://tapp.yuxiaor.com/aster/oauth-third)

第三方应用重定向至寓小二租客授权页面，租客同意后，会携带授权code重定向至指定的redirect地址。

*   请求参数：

| name        | type   | required | description                                 |
| ----------- | ------ | -------- | ------------------------------------------- |
| appId       | String | Y        | appId                                       |
| redirectUrl | String | Y        | 调用方接收地址，需要进行URLEncode的http地址 |

*   返回参数：

携带code等重定向到指定地址

### 2.2 根据code获取租客auth-token(POST：https://www.yuxiaor.com/open/v1/oauth2/authorize-token)

根据code获取authorize\_token。此接口Header需要传入access-token。

*   请求头参数：

| name         | type   | required | description |
| ------------ | ------ | -------- | ----------- |
| access-token | Stirng | Y        | 应用token   |

*   请求参数：

| name | type   | required | description |
| ---- | ------ | -------- | ----------- |
| code | String | Y        | 授权code    |

*   返回参数：

| name             | type   | required | description   |
| ---------------- | ------ | -------- | ------------- |
| authorize\_token | String | Y        | 授权token     |
| refresh\_token   | String | Y        | 访问接口token |
| appId            | String | Y        | appId         |
| openId           | String | Y        | openId        |
| scope            | String | Y        | scope         |
| expires\_in      | Int    | Y        | token有效期   |

返回样例：

```json
{
"errorCode":"0",
"message":"",
"data":{
    "authorize_token":"b3a12835c3234e149365c28526d588f6",
    "expires_in":7200,
    "refresh_token":"7cfff62c5d7641c7abafb001f58e11f1",
    "appId":"1c6b19caf65342dab37859104930c246",
    "openId":"79723ea748d04c0995f26512f8fb97e4",
    "scope":null}
}
```

### 2.3 利用authorize\_token获取租客个人信息(POST：https://www.yuxiaor.com/open/v1/oauth2/authorize-user-info)

根据authorize\_token，openId获取用户信息。此接口Header需要传入access-token。

*   请求头参数：

| name         | type   | required | description |
| ------------ | ------ | -------- | ----------- |
| access-token | Stirng | Y        | 应用token   |

*   请求参数：

| name           | type   | required | description |
| -------------- | ------ | -------- | ----------- |
| authorizeToken | String | Y        | 授权token   |
| openId         | String | Y        | openId      |

*   返回参数：

| name        | type   | required | description |
| ----------- | ------ | -------- | ----------- |
| name        | String | Y        | 姓名        |
| mobilePhone | String | Y        | 手机号      |

返回样例：

```json
{
"errorCode":"0",
"message":"",
"data":{
    "name":"张三",
    "mobilePhone":"13761618888"
}
}
```

## 3.代理租客登陆
### 3.1 通过openid获取租客临时Token接口(GET：https://www.yuxiaor.com/open/v1/oauth2/login-token)

*   请求头参数：

| name          | type   | required | description                                                |
| ------------- | ------ | -------- | ---------------------------------------------------------- |
| access-token  | Stirng | Y        | 应用级token                                                |
| access-openid | Stirng | Y        | 租客用户openid，该参数通过header头携带，key为access-openid |

*   请求参数：void

*   返回参数：

| name       | type   | required | description            |
| ---------- | ------ | -------- | ---------------------- |
| loginToken | String | Y        | 登录token，有效期1分钟 |

*   返回样例：

```json
{
    "errorCode": 0,
    "message": "",
    "data": {
        "loginToken":"ed1648a7c87a44acb1e3fb86450a4aee"
    }
}
```

### 3.2 寓小二租客端登陆页(GET：https://tapp.yuxiaor.com/aster/oauth?oauthToken=${loginToken}&redirectUrl=${redirectUrl}&openId=${openId})

第三方应用获取到租客临时token之后，携带临时token与redirectUrl重定向至寓小二租客端登陆页。其中redirectUrl为第三方想要访问的寓小二租客端页面地址。

### 3.3 寓小二服务端临时token登陆接口(GET：https://api.yuxiaor.com/common/v1/login/access-token)

此接口第三方不需要调用。寓小二前端页面调用寓小二后端接口，校验token有效性并完成登录，返回用户信息及访问令牌。

*   请求参数：

| name  | type   | required | description                               |
| ----- | ------ | -------- | ----------------------------------------- |
| token | String | Y        | 登录临时token，由3.2接口获取，有效期1分钟 |

*   返回参数：

| name             | type   | required | description                            |
| ---------------- | ------ | -------- | -------------------------------------- |
| id               | Long   | N        | 用户ID                                 |
| companyId        | Long   | N        | 公司ID                                 |
| superflag        | Int    | N        | 是否超管：0-非超管；1-超管             |
| userName         | String | N        | 昵称                                   |
| firstName        | String | N        | 名字                                   |
| photo            | String | N        | 头像                                   |
| mobilePhone      | String | N        | 手机号                                 |
| inboxCount       | Int    | N        | 收件箱数量                             |
| userType         | Int    | N        | 用户类型：1-普通用户；2-二房东；3-管家 |
| status           | Int    | N        | 状态                                   |
| gender           | Int    | N        | 性别                                   |
| occupation       | Int    | N        | 职业                                   |
| subscribe        | Int    | N        | 是否关注微信：0-未关注；1-已关注       |
| wechatheadimgurl | String | N        | 微信头像                               |
| constellation    | Int    | N        | 星座                                   |
| email            | String | N        | 邮箱                                   |
| generation       | Int    | N        | 出生年代                               |
| cityArea         | String | N        | 所在城市区域                           |
| flatName         | String | N        | 公寓名称                               |
| description      | String | N        | 描述                                   |
| watchTimes       | Int    | N        | 浏览次数                               |
| access_token     | String | N        | 访问API令牌                            |
| expires_in       | Long   | N        | token有效期                            |
| wishId           | Long   | N        | 心愿单ID                               |
| idCard           | String | N        | 身份证号                               |
| idCardType       | Int    | N        | 证件类型                               |
| country          | Long   | N        | 国家                                   |
| truth            | Int    | N        | 实名认证状态                           |
| hobby            | String | N        | 兴趣爱好                               |
| idNumAddress     | String | N        | 身份证户籍地址                         |
| birthday         | String | N        | 生日                                   |

*   返回样例：

```json
{
    "errorCode": 0,
    "message": "",
    "data": {
        "id": 10001,
        "companyId": 20001,
        "superflag": 0,
        "userName": "张三",
        "firstName": "张",
        "mobilePhone": "13761618888",
        "userType": 1,
        "access_token": "a1b2c3d4e5f67890abcdef1234567890",
        "expires_in": 7200,
        "pmsionCode": ["ORDER_VIEW", "ORDER_EDIT"]
    }
}
```