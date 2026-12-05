# Lolita 广场微信小程序

在微信开发者工具中导入本目录。项目使用原生 WXML、WXSS 和 JavaScript。仓库配置使用 `touristappid` 供本地工程检查。体验版和实际微信会话测试需要项目的小程序 AppID 及开发权限。

## 运行配置

- `app/config.js` 默认指向当前广场公网 HTTPS 服务。真实 AppID 的小程序后台需要配置该主机为 request 和 downloadFile 合法域名，用于目录与分享封面。[微信网络文档](https://developers.weixin.qq.com/miniprogram/dev/framework/ability/network.html)
- 广场首页的「下载 App」是唯一入口。说明页展示 Android 官方发布页。主体与业务域名支持时，把实际可用的官方落地页填入 `downloadWebUrl`，即可从说明页打开 `web-view`。在实际 Android 微信里从入口完整下载并核对正式签名与校验值。 [微信网页容器](https://developers.weixin.qq.com/miniprogram/dev/component/web-view.html) · [Gitee 正式发布](https://gitee.com/aalm1233/lolita/releases)
- 商品详情的「分享商品」和微信右上菜单生成原生消息卡。路由携带当前公开销售动态、商品及适用的规格标识，打开时从 API 核对商品归属和可见性。分享图为按原商品封面生成的 5:4 JPEG。[微信转发文档](https://developers.weixin.qq.com/miniprogram/dev/reference/api/Page.html#onShareAppMessage-Object-object)

## 验证

在仓库根目录执行。

```sh
node --test miniprogram/tests/square.test.js
uv run --offline --with pillow python -m unittest discover -s scripts/square/tests -p 'test_lan_service.py' -v
```

体验版验收用真实 Android 与 iOS 微信，从好友和群聊分别点开商品卡，覆盖冷启动、同款规格、旧卡下架、弱网重试和返回广场。下载验证在 Android 微信里单独执行。

[实施计划和图稿](../docs/plans/2026-12-05-square-wechat-miniprogram.md)
