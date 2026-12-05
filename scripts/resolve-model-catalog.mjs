import { readFile, mkdir, writeFile } from 'node:fs/promises'
import { dirname } from 'node:path'
import assert from 'node:assert/strict'

const [source, lock, output] = process.argv.slice(2)
const catalog = JSON.parse(await readFile(source))
const pins = JSON.parse(await readFile(lock))
const approved = new Set(['Apache-2.0', 'MIT', 'BSD-2-Clause', 'BSD-3-Clause'])
assert.equal(catalog.schemaVersion, 1)
assert.equal(new Set(catalog.models.map(model => model.id)).size, catalog.models.length)
for (const model of catalog.models) {
  assert.match(model.id, /^[a-z0-9][a-z0-9.-]{0,79}$/)
  assert.equal(typeof model.commercialUseOk, 'boolean')
  assert(approved.has(model.licenseSpdx) || (model.experimental && model.licenseSpdx === 'LicenseRef-Gemma'))
  assert(model.experimental || model.commercialUseOk, `Commercial use unresolved for ${model.id}`)
  assert(model.files.length > 0)
  for (const file of model.files) {
    assert.match(file.name, /^[a-zA-Z0-9][a-zA-Z0-9_.-]{1,126}$/)
    if (file.url === 'RESOLVE_AT_BUILD' && pins[model.id]) {
      assert.equal(model.files.length, 1)
      Object.assign(file, pins[model.id])
    }
    if (model.experimental && file.url === 'RESOLVE_AT_BUILD' && file.sha256 === 'RESOLVE_AT_BUILD' && file.sizeBytes === 0) continue
    assert.equal(new URL(file.url).protocol, 'https:')
    assert.match(file.sha256, /^[0-9a-f]{64}$/)
    assert(Number.isSafeInteger(file.sizeBytes) && file.sizeBytes > 0, `Unresolved byte size for ${model.id}`)
  }
}
await mkdir(dirname(output), { recursive: true })
await writeFile(output, JSON.stringify(catalog, null, 2) + '\n')
