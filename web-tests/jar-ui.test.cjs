'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const site = path.join(__dirname, '..', 'docs');

test('jar labels are drawn on their layers without a separate ingredient list', () => {
  const html = fs.readFileSync(path.join(site, 'index.html'), 'utf8');
  const app = fs.readFileSync(path.join(site, 'app.js'), 'utf8');
  assert.doesNotMatch(html, /id="ingredient-legend"/);
  assert.match(html, /id="jar-title"/);
  assert.match(html, /id="jar-canvas"[^>]+aria-describedby="jar-accessible-description"/);
  assert.match(app, /function drawIngredientLabel\(/);
  assert.match(app, /drawIngredientLabel\(context, label, percent, top \+ height \/ 2, height\)/);
  assert.match(app, /layer\.hasDeclaredPercent \? percentLabel\(layer\.ingredient\.declaredPercent\) : ''/);
  assert.match(html, /id="product-visuals"/);
  assert.match(html, /id="product-image"/);
  assert.match(app, /'image_front_url'/);
  assert.match(app, /'selected_images'/);
  assert.match(app, /core\.selectProductPhotoUrls\(product\)/);
  assert.match(app, /core\.buildNutritionJarLayers\(items\)/);
  assert.match(app, /function renderNutritionJar\(items\)/);
  assert.match(app, /renderProductPhoto\(normalized, generation\)/);
});
