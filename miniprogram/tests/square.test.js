const assert = require('node:assert/strict')
const { test } = require('node:test')
const path = require('node:path')
const { feedView, model, compact, emptyFilters, visible } = require('../app/lib/catalog')
const { productView } = require('../app/lib/variants')
const cover = 'images/' + 'a'.repeat(64) + '.webp'
const specificPhoto = 'images/' + 'b'.repeat(64) + '.jpg'
const shop = { id: 'shop', name: '玫瑰裁缝' }
const event = { id: 'rose-batch', title: '暮色格纹', kind: '上新', shopId: 'shop', shopName: shop.name,
  state: '预约中', date: '12月8日开售', productIds: ['rose'], productOptions: [{ id: 'rose', title: '暮色格纹 JSK' }] }
const parts = [{ key: 'dress', name: '暮色格纹 JSK' }]
const product = { id: 'rose', title: '暮色格纹 JSK', pricePhase: 'DEPOSIT',
  images: [{ path: cover, role: 'main', order: 0 }, { path: specificPhoto, role: 'variant', order: 1 }],
  skus: [
    { id: 'red-s', form: 'JSK', color: '酒红', size: 'S', styleFacts: [{ value: '古典风格' }], parts, price: '80' },
    { id: 'blue-m', form: 'JSK', color: '雾蓝', size: 'M', styleFacts: [{ value: '甜美' }], parts, photoPaths: [specificPhoto] },
  ] }

function makePage(file, wx) {
  const location = require.resolve(path.join('..', 'app', 'pages', file, 'index.js'))
  delete require.cache[location]
  let page
  global.Page = (definition) => { page = definition }
  global.wx = wx
  require(location)
  page.data = structuredClone(page.data)
  page.setData = (data) => Object.assign(page.data, data)
  return page
}

function testWx(handler) {
  return { request({ url, success, fail }) {
    Promise.resolve().then(() => handler(new URL(url)))
      .then(([statusCode, data]) => success({ statusCode, data }), fail)
  }, getStorageSync() { return null }, setStorageSync() {}, getWindowInfo() { return { windowWidth: 390 } },
  pageScrollTo() {}, hideShareMenu() {}, showShareMenu() {}, navigateTo({ url }) { this.lastNavigation = url } }
}

test('shop search and combined facets match the same SKU and cover', () => {
  const data = model({ shops: [shop], events: [event], products: [compact(product)] })
  assert.equal(feedView(data, '上新', '玫瑰', { ...emptyFilters, color: '蓝', style: '古典' }).cards.length, 0)
  const { cards } = feedView(data, '上新', '玫瑰', { ...emptyFilters, color: '蓝', style: '甜美' })
  assert.equal(cards[0].sku, 'blue-m')
  assert.match(cards[0].cover, /bbbbbbbb/)
  assert.equal(visible({ ...product, listing: { status: 'OFF_SALE' } }, event), false)
})

test('invalid size falls back to actual available SKU without inventing a price', () => {
  const view = productView(product, event, { color: '雾蓝', size: 'S' })
  assert.equal(view.selection.size, 'M')
  assert.equal(view.selection.sku, 'blue-m')
  assert.equal(view.priceLabel, '报价未确认 · 定金')
})

test('native share path cold opens the exact product and original SKU', async () => {
  const wx = testWx((url) => {
    if (url.pathname === '/v1/square/events/rose-batch') return [200, event]
    if (url.pathname === '/v1/products/rose') return [200, product]
    return [404, {}]
  })
  const detail = makePage('product', wx)
  await detail.onLoad({ eventId: event.id, productId: product.id })
  assert.equal(detail.data.state, 'ready')
  detail.chooseVariant({ currentTarget: { dataset: { key: 'color', value: '雾蓝' } } })
  const card = detail.onShareAppMessage()
  assert.match(card.title, /玫瑰裁缝/)
  assert.match((await card.promise).imageUrl, /variant=share/)
  const recipient = makePage('product', wx)
  await recipient.onLoad(Object.fromEntries(new URL(card.path, 'https://example.test').searchParams))
  assert.equal(recipient.data.productId, product.id)
  assert.equal(recipient.data.view.selection.sku, 'blue-m')
})

test('cold-open legacy event lookup works and unrelated product is unavailable', async () => {
  const wx = testWx((url) => {
    if (url.pathname === '/v1/events') {
      assert.equal(url.searchParams.get('after'), event.id.slice(0, -1))
      return [200, { items: [event], next: null }]
    }
    if (url.pathname === '/v1/products/other') return [200, { ...product, id: 'other' }]
    return [404, {}]
  })
  const detail = makePage('product', wx)
  await detail.onLoad({ eventId: event.id, productId: 'other' })
  assert.equal(detail.data.state, 'unavailable')
  assert.equal(detail.data.shareReady, false)
})

test('browse, filter and single download entrance use the normal page routes', async () => {
  const wx = testWx((url) => {
    assert.equal(url.pathname, '/v1/square/feed')
    return [200, { shops: [shop], events: [event], products: [compact(product)] }]
  })
  const square = makePage('square', wx)
  await square.onLoad()
  square.applyFilter({ currentTarget: { dataset: { key: 'color', value: '蓝' } } })
  const card = square.data.cards[0]
  assert.equal(card.sku, 'blue-m')
  square.openProduct({ currentTarget: { dataset: { id: card.id, productId: card.productId, sku: card.sku } } })
  assert.equal(wx.lastNavigation, '/pages/product/index?eventId=rose-batch&productId=rose&sku=blue-m')
  square.openDownload()
  assert.equal(wx.lastNavigation, '/pages/download/index')
})

test('cached browsing survives network failure; original server can populate the list', async () => {
  const old = { shops: [shop], events: [event], products: [compact(product)] }
  const offline = testWx(() => { throw new Error('offline') })
  offline.getStorageSync = (key) => key === 'square.feed.v1' ? old : ''
  const cached = makePage('square', offline)
  await cached.onLoad()
  assert.equal(cached.data.cards[0].productId, 'rose')
  assert.match(cached.data.warning, /上次/)
  const legacy = testWx((url) => {
    if (url.pathname === '/v1/shops') return [200, { items: [shop], next: null }]
    if (url.pathname === '/v1/events') return [200, { items: [event], next: null }]
    if (url.pathname === '/v1/products/rose') return [200, product]
    return [404, {}]
  })
  const square = makePage('square', legacy)
  await square.onLoad()
  assert.equal(square.data.cards[0].productId, 'rose')
})
