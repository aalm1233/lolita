const { apiBase } = require('../config')
const imagePattern = /^images\/[a-f0-9]{64}\.(?:jpg|jpeg|png|webp)$/
const idPattern = /^[A-Za-z0-9_-]{1,100}$/

function request(path) {
  return new Promise((resolve, reject) => {
    wx.request({
      url: apiBase + path,
      timeout: 16000,
      success({ statusCode, data }) {
        if (statusCode === 200 && data && typeof data === 'object') resolve(data)
        else reject(Object.assign(new Error('Square request failed'), { statusCode }))
      },
      fail: reject,
    })
  })
}

async function records(path) {
  const items = []
  let after = ''
  do {
    const page = await request(`${path}?limit=100&after=${encodeURIComponent(after)}`)
    items.push(...page.items)
    if (page.next && page.next === after) throw new Error('Invalid cursor')
    after = page.next
  } while (after)
  return items
}

function imageUrl(path, variant = 'thumbnail') {
  return imagePattern.test(path) ? `${apiBase}/v1/${path}?variant=${variant}` : ''
}

function product(id) {
  if (!idPattern.test(id)) return Promise.reject(Object.assign(new Error('Invalid product'), { statusCode: 404 }))
  return request('/v1/products/' + id)
}

async function event(id) {
  if (!idPattern.test(id)) throw Object.assign(new Error('Invalid event'), { statusCode: 404 })
  try {
    return await request('/v1/square/events/' + id)
  } catch (error) {
    if (error.statusCode !== 404) throw error
  }
  // The original endpoint uses a strict lexical lower bound on the public identifier.
  let after = id.slice(0, -1)
  do {
    const page = await request(`/v1/events?limit=100&after=${encodeURIComponent(after)}`)
    const match = page.items.find((item) => item.id >= id)
    if (match) {
      if (match.id === id) return match
      break
    }
    if (page.next === after) break
    after = page.next
  } while (after)
  throw Object.assign(new Error('Event not found'), { statusCode: 404 })
}

module.exports = { request, records, imageUrl, product, event, idPattern }
