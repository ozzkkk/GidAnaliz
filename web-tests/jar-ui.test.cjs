'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const site = path.join(__dirname, '..', 'docs');

test('nutrition jar, content jar and product photo render in the requested order', () => {
  const html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
  const app = fs.readFileSync(path.join(site, 'app.js'), 'utf8');
  const nutritionIndex = html.indexOf('id="nutrition-jar-component"');
  const contentIndex = html.indexOf('id="jar-component"');
  const photoIndex = html.indexOf('id="product-image-panel"');
  assert.ok(nutritionIndex >= 0 && nutritionIndex < contentIndex && contentIndex < photoIndex);
  assert.doesNotMatch(html, /id="ingredient-legend"/);
  assert.match(html, /id="nutrition-jar-canvas"[^>]+aria-describedby="nutrition-jar-accessible-description"/);
  assert.match(html, /id="jar-title"/);
  assert.match(html, /id="jar-canvas"[^>]+aria-describedby="jar-accessible-description"/);
  assert.match(app, /function drawIngredientLabel\(/);
  assert.match(app, /core\.buildIngredientCompositionLayers\(entries\)/);
  assert.match(app, /core\.ingredientCompositionHeightFractions\(layers\)/);
  assert.match(app, /function renderNutritionJar\(items, packageQuantity\)/);
  assert.match(app, /function renderIngredientPackageNote\(/);
  assert.match(app, /function renderIngredientNutritionNote\(/);
  assert.match(app, /ingredient-nutrition-note/);
  assert.match(app, /Yüzdesi belirtilmeyen içerikler/);
  assert.match(app, /'ingredients_text_tr', 'ingredients'/);
  assert.match(app, /ingredientEstimates: Array\.isArray\(product\.ingredients\)/);
  assert.match(app, /core\.attachOpenFoodFactsEstimates\(/);
  assert.match(app, /Open Food Facts yüzdeleri tahmindir/);
  assert.match(app, /etiket yüzdeleri korunur/);
  assert.match(app, /tuz değeri, eklenmiş tuzun gramajını tek başına kanıtlamaz/);
  assert.match(app, /kalan paya ayrıca eklenmez/);
  assert.match(app, /core\.scaleNutrientsToPackage\(items, packageQuantity\)/);
  assert.match(app, /farklı 100 g\/100 ml tabanındaki değerler ölçeklenmedi/);
  assert.match(app, /bu pay katkı maddesi anlamına gelmez/);
  assert.match(app, /function drawMaterialTexture\(/);
  assert.match(app, /NUTRITION_LAYER_TEXTURES\[layer\.id\]/);
  assert.match(app, /energy: 'sparkling'/);
  assert.match(app, /carbohydrates: 'cola'/);
  assert.match(app, /nutrition-crystal-texture\.jpg/);
  assert.match(app, /nutrition-grain-texture\.jpg/);
  assert.match(app, /nutrition-liquid-texture\.jpg/);
  assert.match(app, /nutrition-sparkling-texture\.jpg/);
  assert.match(app, /nutrition-cola-texture\.jpg/);
  assert.match(app, /renderProductPhoto\(normalized, generation\)/);
});
