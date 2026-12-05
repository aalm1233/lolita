const api = require('../../lib/api')
const catalog = require('../../lib/catalog')
const cacheKey = 'square.feed.v1'
const modeKey = 'square.mode.v1'
const pageSize = 20
const facets = [
  { key: 'shop', title: '店铺' }, { key: 'color', title: '色系' },
  { key: 'style', title: '风格' }, { key: 'form', title: '款式' },
]

async function legacyFeed() {
  const [shops, events] = await Promise.all([api.records('/v1/shops'), api.records('/v1/events')])
  const ids = Array.from(new Set(events.flatMap((event) => event.productIds)))
  const products = []
  let next = 0
  await Promise.all(Array.from({ length: Math.min(ids.length, 6) }, async () => {
    while (next < ids.length) {
      const id = ids[next++]
      const product = await api.product(id).catch((error) => {
        if (error.statusCode !== 404) throw error
      })
      if (product) products.push(catalog.compact(product))
    }
  }))
  return { shops, events, products }
}

Page({
  data: {
    kinds: catalog.kinds, kind: '上新', query: '', filters: catalog.emptyFilters,
    cards: [], columns: [], mode: 'waterfall', loading: true, warning: '', more: false,
    filterOpen: false, filterGroups: [], selectedFilters: [], narrow: false, failedPhotos: {},
  },

  onLoad() {
    const info = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()
    const fontSize = wx.getAppBaseInfo ? wx.getAppBaseInfo().fontSizeSetting : info.fontSizeSetting
    const cached = wx.getStorageSync(cacheKey)
    const mode = wx.getStorageSync(modeKey)
    this.setData({ narrow: info.windowWidth <= 345 || fontSize >= 22,
      mode: mode === 'grid' ? 'grid' : 'waterfall' })
    if (cached && Array.isArray(cached.events)) this.useSnapshot(cached)
    return this.refresh()
  },

  onPullDownRefresh() {
    return this.refresh().finally(() => wx.stopPullDownRefresh())
  },

  refresh() {
    if (this.pendingRefresh) return this.pendingRefresh
    this.setData({ loading: !this.catalog, warning: '', failedPhotos: {} })
    this.pendingRefresh = api.request('/v1/square/feed').catch((error) => {
      if (error.statusCode === 404) return legacyFeed()
      throw error
    }).then((snapshot) => {
      this.useSnapshot(snapshot)
      try { wx.setStorageSync(cacheKey, snapshot) } catch (_) { /* The live list is still usable. */ }
    }).catch(() => this.setData({
      warning: this.catalog ? '暂时无法刷新，正在显示上次加载的商品' : '广场暂时无法加载',
    })).finally(() => {
      this.pendingRefresh = null
      this.setData({ loading: false })
    })
    return this.pendingRefresh
  },

  useSnapshot(snapshot) {
    this.catalog = catalog.model(snapshot)
    this.updateView()
  },

  updateView() {
    if (!this.catalog) return
    const { kind, query, filters } = this.data
    const result = catalog.feedView(this.catalog, kind, query, filters)
    this.visibleCards = result.cards
    this.shown = pageSize
    const filterGroups = facets.map(({ key, title }) => ({ key, title, options: result.options[key], value: filters[key] }))
    const selectedFilters = filterGroups.filter((group) => group.value).map((group) => ({
      key: group.key, label: group.options.find((option) => option.value === group.value).label,
    }))
    this.setData({ filterGroups, selectedFilters })
    this.renderCards()
  },

  renderCards() {
    const cards = this.visibleCards.slice(0, this.shown)
    const columns = this.data.narrow ? [{ id: 'main', cards }] : [
      { id: 'left', cards: cards.filter((_, index) => index % 2 === 0) },
      { id: 'right', cards: cards.filter((_, index) => index % 2 === 1) },
    ]
    this.setData({ cards, columns, more: cards.length < this.visibleCards.length })
  },

  onReachBottom() {
    if (!this.data.more) return
    this.shown += pageSize
    this.renderCards()
  },

  photoFailed(event) {
    const url = event.currentTarget.dataset.url
    this.setData({ failedPhotos: { ...this.data.failedPhotos, [url]: true } })
  },

  onSearch(event) {
    this.setData({ query: event.detail.value })
    this.updateView()
  },

  clearSearch() {
    this.setData({ query: '' })
    this.updateView()
  },

  chooseKind(event) {
    this.setData({ kind: event.currentTarget.dataset.kind })
    this.updateView()
    wx.pageScrollTo({ scrollTop: 0, duration: 0 })
  },

  chooseMode(event) {
    const { mode } = event.currentTarget.dataset
    this.setData({ mode })
    wx.setStorageSync(modeKey, mode)
  },

  openFilters() { this.setData({ filterOpen: true }) },
  closeFilters() { this.setData({ filterOpen: false }) },
  keepSheetOpen() {},

  applyFilter(event) {
    const { key, value } = event.currentTarget.dataset
    this.setData({ filters: { ...this.data.filters, [key]: this.data.filters[key] === value ? '' : value } })
    this.updateView()
  },

  clearFilters() {
    this.setData({ filters: catalog.emptyFilters })
    this.updateView()
  },

  openProduct(event) {
    const { id, productId, sku } = event.currentTarget.dataset
    const variant = sku && api.idPattern.test(sku) ? '&sku=' + sku : ''
    wx.navigateTo({ url: `/pages/product/index?eventId=${encodeURIComponent(id)}&productId=${encodeURIComponent(productId)}${variant}` })
  },

  openDownload() { wx.navigateTo({ url: '/pages/download/index' }) },
})
