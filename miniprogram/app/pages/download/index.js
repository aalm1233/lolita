const { androidRelease, downloadWebUrl } = require('../../config')

Page({
  data: { androidRelease, hasLandingPage: /^https:\/\//.test(downloadWebUrl) },
  openRelease() { wx.navigateTo({ url: '/pages/release/index' }) },
})
