const { downloadWebUrl } = require('../../config')

Page({
  data: { url: /^https:\/\//.test(downloadWebUrl) ? downloadWebUrl : '', failed: false },
  showFailure() { this.setData({ failed: true }) },
  backToDownload() { wx.redirectTo({ url: '/pages/download/index' }) },
})
