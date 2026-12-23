'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const core = require('../docs/core.js');

test('ingredient parser keeps nested commas, recognized headings, and declared percentages', () => {
  const entries = core.parseIngredients('Ingredients: Chocolate (cocoa mass, sugar), wheat flour 20%, salt (2.5%)');
  assert.equal(entries.length, 3);
  assert.equal(entries[0].name, 'Chocolate (cocoa mass, sugar)');
  assert.equal(entries[1].name, 'wheat flour');
  assert.equal(entries[1].declaredPercent, 20);
  assert.equal(entries[1].percentSuffix, '20%');
  assert.equal(entries[2].declaredPercent, 2.5);
  assert.equal(entries[2].percentSuffix, '(2.5%)');
});

test('translated ingredient names retain source-declared percentages and separators', () => {
  const entries = core.parseIngredients('Zutaten: sugar (35%), wheat flour 20%; salt');
  assert.equal(core.formatTranslatedIngredients(entries, ['şeker', 'buğday unu', 'tuz']), 'şeker (35%), buğday unu 20%; tuz');
  assert.equal(entries[2].declaredPercent, null);
});

test('Open Food Facts estimates attach to matching top-level ingredients while text declarations win', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Wheat flour, Vegetable oils (palm, palm kernel), Hazelnut paste (10%), Milk powder'),
    [
      { text: 'Sugar', percent_estimate: 40 },
      { text: 'Wheat flour', percent_estimate: 30 },
      { text: 'Vegetable oils', percent_estimate: 12 },
      { text: 'Palm', percent_estimate: 7 },
      { text: 'Hazelnut paste', percent_estimate: 8 },
      { text: 'Milk powder', percent_estimate: 10 }
    ]
  );

  assert.deepEqual(entries.map((entry) => entry.openFoodFactsPercentEstimate), [40, 30, 12, 8, 10]);
  assert.equal(entries[3].declaredPercent, 10);
  assert.deepEqual(core.ingredientPercent(entries[3]), { value: 10, source: 'declared' });
  assert.deepEqual(core.ingredientPercent(entries[0]), { value: 40, source: 'openfoodfacts-estimate' });

  const localizedEntries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Salt'),
    [{ text: 'Zucker', percent_estimate: 70 }, { text: 'Salz', percent_estimate: 30 }]
  );
  assert.deepEqual(localizedEntries.map((entry) => entry.openFoodFactsPercentEstimate), [70, 30]);
});

test('unmatched and invalid Open Food Facts estimates stay unmeasured', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Flour, Salt'),
    [{ text: 'Glucose syrup', percent_estimate: 25 }, { text: 'Salt', percent_estimate: 101 }]
  );
  assert.deepEqual(entries.map((entry) => entry.openFoodFactsPercentEstimate), [null, null, null]);
  const summary = core.buildIngredientTextSummary(entries, []);
  assert.ok(summary.rows.every((row) => row.percentage === null && row.source === 'missing'));
});

test('ingredient percentage summary is text-only and does not invent equal shares for unknown values', () => {
  const summary = core.buildIngredientTextSummary(core.parseIngredients('Water, Sugar, Salt'), []);
  assert.deepEqual(summary.rows.map((row) => row.percentage), [null, null, null]);
  assert.ok(summary.rows.every((row) => row.source === 'missing'));
  assert.match(summary.note, /oranları belirlenemiyor/);
  assert.match(summary.note, /Yüzdeler eşit dağıtılmadı/);
  assert.equal(summary.quantifiedTotal, 0);
});

test('ingredient percentage summary marks OFF estimates and preserves declared values without normalization', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Hazelnut paste (10%), Sugar, Flour'),
    [
      { text: 'Hazelnut paste', percent_estimate: 7 },
      { text: 'Sugar', percent_estimate: 60 },
      { text: 'Flour', percent_estimate: 40 }
    ]
  );
  const summary = core.buildIngredientTextSummary(entries, ['Fındık ezmesi', 'Şeker', 'Un']);
  assert.deepEqual(summary.rows.map((row) => row.percentage), [10, 60, 40]);
  assert.deepEqual(summary.rows.map((row) => row.source), ['declared', 'openfoodfacts-estimate', 'openfoodfacts-estimate']);
  assert.equal(summary.quantifiedTotal, 110);
  assert.equal(summary.inconsistent, true);
  assert.match(summary.note, /Open Food Facts tahminleri/);
  assert.match(summary.note, /üretici tarafından doğrulanmış reçete değildir/);
  assert.match(summary.note, /%110 ile tutarlı değil/);
  assert.match(summary.note, /normalize edilmedi/);
  assert.equal(summary.rows[0].percentage, 10);
});

test('ingredient percentage summary identifies unmeasured remainder without assigning it to an ingredient', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar, Flour, Salt'),
    [{ text: 'Sugar', percent_estimate: 50 }, { text: 'Flour', percent_estimate: 30 }]
  );
  const summary = core.buildIngredientTextSummary(entries, ['Şeker', 'Un', 'Tuz']);
  assert.deepEqual(summary.rows.map((row) => row.percentage), [50, 30, null]);
  assert.match(summary.note, /Tuz/);
  assert.match(summary.note, /kalan yaklaşık %20/);
  assert.match(summary.note, /katkı maddesi olduğu varsayılmaz/);
});

test('declared ingredient percentages calculate package mass while excluding estimates', () => {
  const entries = core.attachOpenFoodFactsEstimates(
    core.parseIngredients('Sugar 20%, Cocoa 10%, Milk powder, Salt'),
    [
      { text: 'Sugar', percent_estimate: 18 },
      { text: 'Cocoa', percent_estimate: 9 },
      { text: 'Milk powder', percent_estimate: 30 }
    ]
  );
  const note = core.buildDeclaredIngredientPackageSummary(entries, ['Şeker', 'Kakao', 'Süt tozu', 'Tuz'], '2 x 150 g');
  assert.match(note, /tam 300 g pakette/);
  assert.match(note, /Şeker ≈ 60 g/);
  assert.match(note, /Kakao ≈ 30 g/);
  assert.doesNotMatch(note, /Süt tozu/);
  assert.doesNotMatch(note, /Tuz/);
  assert.match(note, /Open Food Facts tahminleri bu paket gramı hesabına dahil edilmedi/);
});

test('declared remainder mass is described as unreported, not as an additive or named ingredient', () => {
  const entries = core.parseIngredients('Sugar 20%, Cocoa 10%, Water, Salt');
  const note = core.buildDeclaredIngredientPackageSummary(entries, ['Şeker', 'Kakao', 'Su', 'Tuz'], '250 g');
  assert.match(note, /Şeker ≈ 50 g/);
  assert.match(note, /Kakao ≈ 25 g/);
  assert.match(note, /Yüzdesi belirtilmeyen içerikler \(Su, Tuz\) ≈ 175 g/);
  assert.match(note, /Kalan miktar katkı maddesi varsayılmaz/);
});

test('ingredient package mass is not inferred from volume or from percentages over one hundred', () => {
  const declared = core.parseIngredients('Sugar 20%');
  assert.match(core.buildDeclaredIngredientPackageSummary(declared, [], '330 ml'), /yoğunluk bilgisi yok/);
  assert.match(
    core.buildDeclaredIngredientPackageSummary(core.parseIngredients('Sugar 70%, Cocoa 40%'), [], '250 g'),
    /toplamı %100'ü aşıyor/
  );
});

test('package quantity parser scales only nutrients with matching mass or volume basis', () => {
  assert.deepEqual(core.parsePackageQuantity('2 x 150 g'), { amount: 300, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('0,5 kg'), { amount: 500, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('0.250 kg'), { amount: 250, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('1.000 g'), { amount: 1000, unit: 'g' });
  assert.deepEqual(core.parsePackageQuantity('330 ml'), { amount: 330, unit: 'ml' });
  const totals = core.scaleNutrientsToPackage([
    { id: 'sugars', amount: 12, unit: 'g', basis: '100g' },
    { id: 'salt', amount: 0.8, unit: 'g', basis: '100g' },
    { id: 'energy', amount: 45, unit: 'kcal', basis: '100ml' }
  ], '200g');
  assert.deepEqual(totals.map((item) => item.packageAmount), [24, 1.6]);
  assert.deepEqual(core.scaleNutrientsToPackage([{ amount: 12, basis: '100g' }], '330ml'), []);
  const volumeTotals = core.scaleNutrientsToPackage([
    { id: 'sugars', amount: 10, unit: 'g', basis: '100ml' },
    { id: 'energy', amount: 45, unit: 'kcal', basis: '100g' }
  ], '2 x 250 ml');
  assert.deepEqual(volumeTotals.map((item) => item.packageAmount), [50]);
});

test('source language detection distinguishes label languages and prioritizes OFF metadata', () => {
  assert.equal(core.detectSourceLanguage('Ingredients: sugar, salt, water', {}), 'en');
  assert.equal(core.detectSourceLanguage('Zutaten: Wasser, Zucker, Salz', {}), 'de');
  assert.equal(core.detectSourceLanguage('Açúcar, óleo, água', {}), 'pt');
  assert.equal(core.detectSourceLanguage('İçindekiler: şeker, su, tuz', {}), 'tr');
  assert.equal(core.detectSourceLanguage('Sugar, salt', { lc: 'fr' }), 'fr');
  assert.equal(core.detectSourceLanguage('Sugar, salt', { languages_tags: ['it:italian'] }), 'it');
});

test('manual product safeguards require exact barcode, a name, explicit food attestation, and a not-found result', () => {
  assert.equal(core.isValidBarcode('12345678'), true);
  assert.equal(core.isValidBarcode('1234567'), false);
  assert.equal(core.isValidBarcode('1234567X'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: 'Yerel ürün', attestedFood: true, verified: false
  }, '12345678'), true);
  assert.equal(core.isValidManualProduct({
    barcode: '12345679', name: 'Başka ürün', attestedFood: true, verified: false
  }, '12345678'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: ' ', attestedFood: true, verified: false
  }, '12345678'), false);
  assert.equal(core.isValidManualProduct({
    barcode: '12345678', name: 'Ürün', attestedFood: false, verified: false
  }, '12345678'), false);
  const validContext = {
    barcode: '12345678', activeBarcode: '12345678',
    activeLookup: { kind: 'not-found', barcode: '12345678' },
    productName: 'Yerel ürün', foodAttested: true, existingProduct: false
  };
  assert.equal(core.canCreateManualProduct(validContext), true);
  assert.equal(core.canCreateManualProduct({ ...validContext, activeLookup: { kind: 'online-food', barcode: '12345678' } }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, barcode: '87654321' }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, existingProduct: true }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, foodAttested: false }), false);
  assert.equal(core.canCreateManualProduct({ ...validContext, productName: '' }), false);
});

test('offline ingredient dictionary translates common terms without changing unknown terms', () => {
  const result = core.translateWithDictionary('Sugar, vegetable oil, cocoa butter, salt, Xylitol');
  assert.equal(result.text, 'şeker, bitkisel yağ, kakao yağı, tuz, Xylitol');
  assert.equal(result.replacements, 4);
});
