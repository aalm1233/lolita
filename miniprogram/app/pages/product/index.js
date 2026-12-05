const api = require('../../lib/api')
const catalog = require('../../lib/catalog')
const { productView } = require('../../lib/variants')

function unavailable() {
  return Object.assign(new Error('Unavailable product'), { statusCode: 404 })
}

Page({
  data: { state: 'loading', productId: '', productOptions: [], imageIndex: 0, badHero: false, detailsOpen: false, shareReady: false },

  onLoad(options) {
    this.ids = { eventId: options.eventId || '', productId: options.productId || '' }
    this.initialChoice = {
      sku: api.idPattern.test(options.sku || '') ? options.sku : '',
      part: api.idPattern.test(options.part || '') ? options.part : '',
    }
    return this.loadProduct()
  },

  async loadProduct() {
    const generation = (this.generation || 0) + 1
    this.generation = generation
    if (wx.hideShareMenu) wx.hideShareMenu()
    this.setData({ state: 'loading', shareReady: false })
    try {
      const { eventId, productId } = this.ids
      const [event, product] = await Promise.all([this.currentEvent || api.event(eventId), api.product(productId)])
      if (this.generation !== generation) return
      if (product.id !== productId || !event.productIds.includes(productId) || !catalog.visible(product, event)) throw unavailable()
      this.currentEvent = event
      this.currentProduct = product
      const [shops, variants] = await Promise.all([
        event.shopName ? [] : api.records('/v1/shops').catch(() => []),
        event.productOptions || Promise.all(event.productIds.map(async (id) => {
          const candidate = id === productId ? product : await api.product(id).catch(() => null)
          return catalog.visible(candidate, event) ? { id, title: candidate.title } : null
        })),
      ])
      if (this.generation !== generation) return
      const shop = event.shopName || (shops.find((item) => item.id === event.shopId) || {}).name || ''
      const productOptions = variants.filter(Boolean)
      this.setData({ shop, productId, productOptions, label: catalog.eventLabel(event), time: catalog.eventTime(event),
        detail: [event.state, event.detail, event.note].filter(Boolean).join('\n'), state: 'ready', shareReady: true })
      this.applyChoice(this.initialChoice || {})
      this.initialChoice = {}
      if (wx.showShareMenu) wx.showShareMenu({ menus: ['shareAppMessage'] })
    } catch (error) {
      if (this.generation !== generation) return
      this.setData({ state: error.statusCode === 404 ? 'unavailable' : 'retry' })
    }
  },

  chooseProduct(event) {
    const { id } = event.currentTarget.dataset
    if (id === this.ids.productId) return
    this.ids = { ...this.ids, productId: id }
    return this.loadProduct()
  },

  chooseVariant(event) {
    const { key, value } = event.currentTarget.dataset
    const selection = { ...this.data.view.selection, sku: '', [key]: value }
    if (key === 'sku') {
      this.applyChoice({ part: selection.part, sku: value })
    } else {
      this.applyChoice(key === 'part' ? { part: value } : selection)
    }
  },

  applyChoice(selection) {
    const view = productView(this.currentProduct, this.currentEvent, selection)
    this.setData({ view, imageIndex: 0, badHero: false })
    const cover = view.pictures[0]
    this.shareCover = this.prepareShareCover(cover)
  },

  prepareShareCover(cover) {
    if (!cover) return null
    const url = api.imageUrl(cover.path, 'share')
    if (!wx.getImageInfo) return Promise.resolve(url)
    return new Promise((resolve) => {
      wx.getImageInfo({ src: url, success: (result) => resolve(result.path || url), fail: () => resolve('') })
    })
  },

  chooseImage(event) { this.setData({ imageIndex: event.currentTarget.dataset.index, badHero: false }) },

  heroError(event) {
    if (event.currentTarget.dataset.path === this.data.view.pictures[this.data.imageIndex]?.path) {
      this.setData({ badHero: true })
    }
  },

  openImage(event) {
    const current = event.currentTarget.dataset.url
    const { pictures, materials } = this.data.view
    const urls = [...pictures, ...materials.flatMap((material) => material.pictures)].map((photo) => photo.original)
    if (current && urls.includes(current)) wx.previewImage({ current, urls: Array.from(new Set(urls)) })
  },

  toggleDetails() { this.setData({ detailsOpen: !this.data.detailsOpen }) },

  backToSquare() {
    if (getCurrentPages().length > 1) wx.navigateBack()
    else wx.reLaunch({ url: '/pages/square/index' })
  },

  onShareAppMessage() {
    if (!this.data.shareReady) return { title: 'Lolita 广场', path: '/pages/square/index' }
    const { eventId, productId } = this.ids
    const { sku, part } = this.data.view.selection
    const name = this.data.view.name
    const cover = this.data.view.pictures[0]
    const title = [name, this.data.shop].filter(Boolean).join(' · ')
    const path = `/pages/product/index?eventId=${encodeURIComponent(eventId)}&productId=${encodeURIComponent(productId)}`
      + (sku && api.idPattern.test(sku) ? '&sku=' + sku : '')
      + (part && api.idPattern.test(part) ? '&part=' + part : '')
    const imageUrl = cover && /\.(jpg|jpeg|png)$/.test(cover.path) ? cover.original : '/assets/share-default.png'
    const message = { title, path, imageUrl }
    if (this.shareCover) message.promise = this.shareCover.then((prepared) => ({ ...message, promise: undefined, imageUrl: prepared || imageUrl }))
    return message
  },
})
