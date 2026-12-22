/* Small dependency-free domain layer shared by the GitHub Pages UI and Node tests. */
(function (root) {
  'use strict';

  const KNOWN_PREFIX = /^(?:ingredients?|zutaten|ingrédients?|ingredientes?|ingredienti|ingrediënten|içindekiler)\s*:\s*/i;
  const NUMBER = '(\\d{1,3}(?:[.,]\\d+)?)';
  const PAREN_PERCENT = new RegExp('^\\s*(\\(\\s*(?:%\\s*' + NUMBER + '|' + NUMBER + '\\s*%)\\s*\\))\\s*$');
  const TRAILING_PERCENT = new RegExp('^\\s+(%\\s*' + NUMBER + '|' + NUMBER + '\\s*%)\\s*$');

  function normalizeText(value) {
    return String(value == null ? '' : value)
      .toLocaleLowerCase('tr-TR')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/ı/g, 'i')
      .replace(/\s+/g, ' ')
      .trim();
  }

  function stripIngredientPrefix(text) {
    return String(text == null ? '' : text).trim().replace(KNOWN_PREFIX, '').trim();
  }

  function splitIngredientText(text) {
    const source = stripIngredientPrefix(text);
    if (!source) return [];
    const parts = [];
    let start = 0;
    let parentheses = 0;
    let brackets = 0;
    for (let index = 0; index < source.length; index += 1) {
      const character = source[index];
      if (character === '(') parentheses += 1;
      else if (character === ')') parentheses = Math.max(0, parentheses - 1);
      else if (character === '[') brackets += 1;
      else if (character === ']') brackets = Math.max(0, brackets - 1);
      else if ((character === ',' || character === ';') && parentheses === 0 && brackets === 0) {
        const raw = source.slice(start, index).trim();
        if (raw) parts.push({ raw, separatorAfter: character });
        start = index + 1;
      }
    }
    const last = source.slice(start).trim();
    if (last) parts.push({ raw: last, separatorAfter: '' });
    if (parts.length) parts[parts.length - 1].separatorAfter = '';
    return parts;
  }

  function parsePercentSuffix(raw) {
    const trimmed = String(raw || '').trim();
    const parenthesized = trimmed.match(/\s*(\(\s*(?:(?:%\s*)(\d{1,3}(?:[.,]\d+)?)|((?:\d{1,3}(?:[.,]\d+)?)\s*%))\s*\))\s*$/);
    const trailing = parenthesized ? null : trimmed.match(/\s+(?:(?:%\s*)(\d{1,3}(?:[.,]\d+)?)|((?:\d{1,3}(?:[.,]\d+)?)\s*%))\s*$/);
    const match = parenthesized || trailing;
    if (!match) return { name: trimmed, declaredPercent: null, percentSuffix: '' };
    const numberText = parenthesized
      ? (parenthesized[2] || (parenthesized[3] || '').replace(/\s*%$/, ''))
      : (trailing[1] || (trailing[2] || '').replace(/\s*%$/, ''));
    const percent = Number(numberText.replace(',', '.'));
    if (!Number.isFinite(percent) || percent < 0 || percent > 100) {
      return { name: trimmed, declaredPercent: null, percentSuffix: '' };
    }
    const suffix = trimmed.slice(match.index).trim();
    const name = trimmed.slice(0, match.index).trim();
    if (!name) return { name: trimmed, declaredPercent: null, percentSuffix: '' };
    return { name, declaredPercent: percent, percentSuffix: suffix };
  }

  function parseIngredients(text) {
    return splitIngredientText(text).map((part) => {
      const parsed = parsePercentSuffix(part.raw);
      return {
        raw: part.raw,
        name: parsed.name,
        declaredPercent: parsed.declaredPercent,
        percentSuffix: parsed.percentSuffix,
        separatorAfter: part.separatorAfter
      };
    });
  }

  function formatTranslatedIngredients(entries, translations) {
    return entries.map((entry, index) => {
      const translated = String(translations[index] == null ? entry.name : translations[index]).trim();
      const suffix = entry.percentSuffix ? ' ' + entry.percentSuffix : '';
      const separator = entry.separatorAfter ? entry.separatorAfter + ' ' : '';
      return translated + suffix + (index < entries.length - 1 ? separator || ', ' : '');
    }).join('');
  }

  function formatLayerLabel(value) {
    const label = String(value == null ? '' : value)
      .replace(/_/g, ' ')
      .replace(/`+/g, '')
      .replace(/\s+/g, ' ')
      .replace(/\s+([,;.:)])/g, '$1')
      .replace(/^[,;.:\s]+|[,;.:\s]+$/g, '')
      .trim();
    if (!label) return 'İçerik';
    const firstCharacter = label.slice(0, 1).toLocaleUpperCase('tr-TR');
    return firstCharacter + label.slice(1);
  }

  const PRODUCT_IMAGE_HOSTS = new Set(['images.openfoodfacts.org', 'static.openfoodfacts.org']);

  function safeProductImageUrl(value) {
    const raw = String(value == null ? '' : value).trim();
    if (!raw) return null;
    try {
      const url = new URL(raw);
      if (url.protocol !== 'https:'
        || !PRODUCT_IMAGE_HOSTS.has(url.hostname.toLowerCase())
        || url.username
        || url.password
        || url.port) return null;
      return url.href;
    } catch (_error) {
      return null;
    }
  }

  function selectProductPhotoUrls(product) {
    const data = product && typeof product === 'object' ? product : {};
    const selectedFront = data.selected_images && data.selected_images.front;
    const candidates = [data.image_front_url];
    const languageRank = (language) => ({ en: 0, tr: 1 }[String(language).toLowerCase()] ?? 2);

    ['display', 'large', '400', 'small', 'thumb'].forEach((size) => {
      const variants = selectedFront && selectedFront[size];
      if (typeof variants === 'string') {
        candidates.push(variants);
      } else if (variants && typeof variants === 'object' && !Array.isArray(variants)) {
        Object.keys(variants)
          .sort((a, b) => languageRank(a) - languageRank(b) || a.localeCompare(b))
          .forEach((language) => {
            if (typeof variants[language] === 'string') candidates.push(variants[language]);
          });
      }
    });
    candidates.push(data.image_front_small_url, data.image_url);
    return candidates
      .map(safeProductImageUrl)
      .filter((url, index, urls) => url && urls.indexOf(url) === index);
  }

  function ingredientPercent(entry) {
    if (!entry || typeof entry !== 'object') return null;
    const declared = Number(entry.declaredPercent);
    if (entry.declaredPercent != null && Number.isFinite(declared) && declared >= 0 && declared <= 100) {
      return { value: declared, source: 'declared' };
    }
    const estimateValue = entry.openFoodFactsPercentEstimate;
    const estimate = typeof estimateValue === 'number'
      ? estimateValue
      : Number(String(estimateValue == null ? '' : estimateValue).replace(',', '.'));
    if (estimateValue != null && Number.isFinite(estimate) && estimate >= 0 && estimate <= 100) {
      return { value: estimate, source: 'openfoodfacts-estimate' };
    }
    return null;
  }

  function normalizeIngredientKey(value) {
    return normalizeText(value)
      .replace(/\([^)]*\)|\[[^\]]*\]/g, ' ')
      .replace(/(?:%\s*\d{1,3}(?:[.,]\d+)?|\d{1,3}(?:[.,]\d+)?\s*%)/g, ' ')
      .replace(/[^a-z0-9]+/g, ' ')
      .trim()
      .replace(/\s+/g, ' ');
  }

  function attachOpenFoodFactsEstimates(entries, sourceIngredients) {
    const source = Array.isArray(entries) ? entries : [];
    const candidates = Array.isArray(sourceIngredients) ? sourceIngredients.map((ingredient, index) => {
      const rawPercent = ingredient && ingredient.percent_estimate;
      const percent = typeof rawPercent === 'number'
        ? rawPercent
        : Number(String(rawPercent == null ? '' : rawPercent).replace(',', '.'));
      return {
        index,
        key: normalizeIngredientKey(ingredient && ingredient.text),
        percent: rawPercent != null && Number.isFinite(percent) && percent >= 0 && percent <= 100 ? percent : null
      };
    }) : [];
    const used = new Set();
    const directMatches = new Map();
    source.forEach((entry, entryIndex) => {
      const key = normalizeIngredientKey(entry && entry.name);
      const candidate = candidates.find((item) => item.percent != null && item.key && item.key === key && !used.has(item.index));
      if (candidate) {
        used.add(candidate.index);
        directMatches.set(entryIndex, candidate);
      }
    });
    const orderMatches = source.length === candidates.length
      && candidates.every((item) => item.key && item.percent != null)
      && Array.from(directMatches.entries()).every(([entryIndex, candidate]) => entryIndex === candidate.index);

    return source.map((entry, index) => {
      const candidate = directMatches.get(index)
        || (orderMatches && !used.has(index) ? candidates[index] : null);
      if (candidate) used.add(candidate.index);
      return {
        ...entry,
        openFoodFactsPercentEstimate: candidate ? candidate.percent : null
      };
    });
  }

  function buildIngredientLayerFallback(entries) {
    const source = Array.isArray(entries) ? entries : [];
    const unmeasured = source.filter((entry) => !ingredientPercent(entry)).slice().reverse();
    const measured = source
      .filter((entry) => ingredientPercent(entry))
      .slice()
      .sort((a, b) => ingredientPercent(a).value - ingredientPercent(b).value);
    return unmeasured.concat(measured).map((ingredient) => {
      const amount = ingredientPercent(ingredient);
      return {
        ingredient,
        material: classifyMaterial(ingredient.name),
        hasDeclaredPercent: amount != null && amount.source === 'declared',
        hasEstimatedPercent: amount != null && amount.source === 'openfoodfacts-estimate',
        hasReportedPercent: amount != null
      };
    });
  }

  function ingredientLayerHeightFractions(layers) {
    if (!layers || layers.length === 0) return [];
    const measuredCount = layers.reduce((count, layer) => count + (layer.hasReportedPercent ? 1 : 0), 0);
    const unmeasuredCount = layers.length - measuredCount;
    const unmeasuredShare = unmeasuredCount === 0
      ? 0
      : measuredCount === 0
        ? 1
        : Math.min(0.06 + 0.06 * unmeasuredCount, 0.42);
    const measuredShare = 1 - unmeasuredShare;
    const reportedTotal = layers.reduce((sum, layer) => sum + (ingredientPercent(layer.ingredient)?.value || 0), 0);
    return layers.map((layer) => {
      const percent = ingredientPercent(layer.ingredient)?.value;
      if (percent == null) return unmeasuredShare / unmeasuredCount;
      if (reportedTotal > 0) return measuredShare * percent / reportedTotal;
      return measuredShare / measuredCount;
    });
  }

  function buildIngredientCompositionLayers(entries) {
    const source = Array.isArray(entries) ? entries : [];
    if (!source.length) return [];
    const measured = source.filter((entry) => ingredientPercent(entry));
    const unmeasured = source.filter((entry) => !ingredientPercent(entry));
    const quantifiedTotal = measured.reduce((sum, entry) => sum + ingredientPercent(entry).value, 0);
    const hasEstimates = measured.some((entry) => ingredientPercent(entry).source === 'openfoodfacts-estimate');

    if (!measured.length) {
      return source.slice().reverse().map((ingredient) => ({
        ingredient,
        material: classifyMaterial(ingredient.name),
        hasDeclaredPercent: false,
        hasEstimatedPercent: false,
        hasReportedPercent: false,
        sharePercent: 100 / source.length,
        isRemainder: false,
        isIllustrative: true,
        normalizedForDisplay: false,
        groupedIngredientNames: []
      }));
    }

    const inconsistent = quantifiedTotal > 100 || (quantifiedTotal >= 100 && unmeasured.length > 0);
    if (inconsistent) {
      const fallbackLayers = buildIngredientLayerFallback(source);
      const fractions = ingredientLayerHeightFractions(fallbackLayers);
      return fallbackLayers.map((layer, index) => ({
        ...layer,
        sharePercent: fractions[index] * 100,
        isRemainder: false,
        isIllustrative: true,
        normalizedForDisplay: true,
        groupedIngredientNames: []
      }));
    }

    const layers = [];
    const remainderPercent = Math.max(0, 100 - quantifiedTotal);
    if (remainderPercent > 1e-8) {
      const remainderName = unmeasured.length
        ? 'Yüzdesi belirtilmeyen içerikler'
        : hasEstimates ? 'Tahmin edilmeyen kısım' : 'Bildirilmeyen kısım';
      layers.push({
        ingredient: {
          name: remainderName,
          declaredPercent: null,
          openFoodFactsPercentEstimate: null,
          raw: '',
          percentSuffix: '',
          separatorAfter: ''
        },
        material: 'generic',
        hasDeclaredPercent: false,
        hasEstimatedPercent: false,
        hasReportedPercent: false,
        sharePercent: remainderPercent,
        isRemainder: true,
        isIllustrative: false,
        normalizedForDisplay: false,
        groupedIngredientNames: unmeasured.map((entry) => entry.name)
      });
    }
    measured.slice().sort((a, b) => ingredientPercent(a).value - ingredientPercent(b).value).forEach((ingredient) => {
      const amount = ingredientPercent(ingredient);
      layers.push({
        ingredient,
        material: classifyMaterial(ingredient.name),
        hasDeclaredPercent: amount.source === 'declared',
        hasEstimatedPercent: amount.source === 'openfoodfacts-estimate',
        hasReportedPercent: true,
        sharePercent: amount.value,
        isRemainder: false,
        isIllustrative: false,
        normalizedForDisplay: false,
        groupedIngredientNames: []
      });
    });
    return layers;
  }

  function ingredientCompositionHeightFractions(layers) {
    const source = Array.isArray(layers) ? layers : [];
    const total = source.reduce((sum, layer) => sum + Math.max(0, layer.sharePercent || 0), 0);
    const scale = total > 100 ? 100 / total : 1;
    return source.map((layer) => Math.max(0, layer.sharePercent || 0) * scale / 100);
  }

  function parseQuantityAmount(value, unit) {
    const compact = String(value).replace(/\s/g, '');
    const turkishThousands = compact.match(/^(\d{1,3})\.(\d{3})$/);
    if (turkishThousands && !/^0+$/.test(turkishThousands[1]) && ['g', 'mg', 'ml', 'cl'].includes(unit)) {
      return Number(`${turkishThousands[1]}${turkishThousands[2]}`);
    }
    return Number(compact.replace(',', '.'));
  }

  function parsePackageQuantity(value) {
    const text = String(value == null ? '' : value).trim().toLowerCase();
    if (!text) return null;
    const multiplied = text.match(/^\s*(\d+(?:[.,]\d+)?)\s*[x×]\s*(\d+(?:[.,]\d+)?)\s*(kg|mg|g|ml|cl|l)\b/i);
    const quantity = multiplied || text.match(/(\d+(?:[.,]\d+)?)\s*(kg|mg|g|ml|cl|l)\b/i);
    if (!quantity) return null;
    const count = multiplied ? Number(quantity[1].replace(',', '.')) : 1;
    const amountText = multiplied ? quantity[2] : quantity[1];
    const unit = String(quantity[multiplied ? 3 : 2]).toLowerCase();
    const amount = parseQuantityAmount(amountText, unit);
    if (!Number.isFinite(count) || !Number.isFinite(amount) || count <= 0 || amount <= 0) return null;
    if (unit === 'kg') return { amount: count * amount * 1000, unit: 'g' };
    if (unit === 'mg') return { amount: count * amount / 1000, unit: 'g' };
    if (unit === 'l') return { amount: count * amount * 1000, unit: 'ml' };
    if (unit === 'cl') return { amount: count * amount * 10, unit: 'ml' };
    return { amount: count * amount, unit: unit === 'g' ? 'g' : 'ml' };
  }

  function scaleNutrientsToPackage(items, quantity) {
    const packageQuantity = parsePackageQuantity(quantity);
    if (!packageQuantity || !Array.isArray(items)) return [];
    const expectedBasis = packageQuantity.unit === 'g' ? '100g' : '100ml';
    return items.filter((item) => item
      && item.basis === expectedBasis
      && typeof item.amount === 'number'
      && Number.isFinite(item.amount)
      && item.amount >= 0
    ).map((item) => ({
      ...item,
      packageAmount: item.amount * packageQuantity.amount / 100,
      packageUnit: item.unit
    }));
  }

  function buildNutritionLayers(items) {
    if (!Array.isArray(items)) return [];
    return items.map((item, index) => {
      if (!item || typeof item !== 'object') return null;
      const label = String(item.label || '').trim();
      const amount = item.amount;
      const referencePercent = item.referencePercent;
      if (!label
        || typeof amount !== 'number' || !Number.isFinite(amount) || amount < 0
        || typeof referencePercent !== 'number' || !Number.isFinite(referencePercent) || referencePercent < 0) return null;
      return {
        ...item,
        label,
        amount,
        referencePercent,
        order: Number.isInteger(item.order) ? item.order : index
      };
    }).filter(Boolean).sort((a, b) =>
      a.referencePercent - b.referencePercent
      || a.order - b.order
      || String(a.id || '').localeCompare(String(b.id || ''))
    );
  }

  function nutritionLayerHeightFractions(layers) {
    if (!Array.isArray(layers) || layers.length === 0) return [];
    const count = layers.length;
    const minimumFraction = Math.min(0.115, 0.8 / count);
    const remainingFraction = 1 - minimumFraction * count;
    const totalReferencePercent = layers.reduce((sum, layer) => sum + Math.max(0, layer.referencePercent || 0), 0);
    return layers.map((layer) => minimumFraction + (totalReferencePercent > 0
      ? remainingFraction * Math.max(0, layer.referencePercent || 0) / totalReferencePercent
      : remainingFraction / count));
  }

  function classifyMaterial(name) {
    const normalized = normalizeText(name);
    const words = new Set(normalized.split(/[^a-z0-9]+/).filter(Boolean));
    const has = (...tokens) => tokens.some((token) => token.includes(' ')
      ? normalized.includes(token)
      : words.has(token));
    if (has('sugar', 'sucre', 'zucker', 'zucchero', 'azucar', 'acucar', 'sakkaroz', 'sucrose', 'glucose', 'glikoz', 'glucose syrup', 'fructose', 'fruktoz', 'dextrose', 'dekstroz', 'maltose', 'maltodextrin')) return 'sugar';
    if (has('cocoa', 'cacao', 'kakao', 'chocolate', 'chocolat', 'schokolade', 'cioccolato', 'cikolata')) return 'cocoa';
    if (has('salt', 'sel', 'salz', 'sale', 'sal', 'tuz', 'sodium chloride', 'sodyum klorur')) return 'salt';
    if (has('milk', 'lait', 'milch', 'latte', 'leche', 'leite', 'sut', 'cream', 'creme', 'krema', 'yogurt', 'yoghurt', 'yaourt', 'joghurt', 'cheese', 'fromage', 'kase', 'peynir', 'butter', 'beurre', 'tereyagi', 'whey', 'serum')) return 'dairy';
    if (has('oil', 'huile', 'ol', 'olio', 'aceite', 'oleo', 'yag', 'olive oil', 'zeytinyagi', 'sunflower', 'aycicek', 'coconut', 'hindistan cevizi', 'vegetable oil', 'bitkisel yag', 'rapeseed')) return 'oil';
    if (has('honey', 'miel', 'honig', 'miele', 'bal', 'syrup', 'sirop', 'sirup', 'surup', 'molasses', 'melasse', 'pekmez')) return 'honey';
    if (has('water', 'eau', 'wasser', 'acqua', 'agua', 'su')) return 'water';
    if (has('yeast', 'dry yeast', 'active dry yeast', 'instant yeast', 'baker yeast', 'levure', 'hefe', 'maya')) return 'yeast';
    if (has('flour', 'farine', 'mehl', 'farina', 'harina', 'farinha', 'un', 'unu', 'rye flour', 'wholegrain flour', 'whole grain flour', 'cavdar unu', 'bugday unu', 'starch', 'amidon', 'starke', 'fecule', 'nisasta', 'tapioca', 'manioc')) return 'flour';
    if (has('rye', 'cavdar', 'rice', 'riz', 'reis', 'riso', 'arroz', 'pirinc', 'oat', 'oats', 'avoine', 'hafer', 'avena', 'yulaf', 'corn', 'mais', 'maize', 'misir', 'wheat', 'ble', 'weizen', 'trigo', 'bugday', 'barley', 'orge', 'gerste', 'cebada', 'arpa', 'grain', 'cereal', 'cereals', 'semolina', 'semoule', 'griess', 'irmik', 'quinoa', 'kinoa', 'sesame', 'sesam', 'susam')) return 'grain';
    if (has('herb', 'herbs', 'spice', 'spices', 'epice', 'gewurz', 'baharat', 'parsley', 'persil', 'petersilie', 'maydanoz', 'basil', 'basilic', 'basilikum', 'feslegen', 'mint', 'menthe', 'minze', 'nane', 'thyme', 'thym', 'thymian', 'kekik')) return 'herb';
    return 'generic';
  }

  const DICTIONARY = [
    ['glucose-fructose syrup', 'glikoz-fruktoz şurubu'], ['glucose syrup', 'glikoz şurubu'], ['fructose syrup', 'fruktoz şurubu'],
    ['vegetable oil', 'bitkisel yağ'], ['vegetable oils', 'bitkisel yağlar'], ['vegetable fat', 'bitkisel yağ'], ['vegetable fats', 'bitkisel yağlar'],
    ['sunflower oil', 'ayçiçek yağı'], ['olive oil', 'zeytinyağı'], ['coconut oil', 'hindistan cevizi yağı'], ['palm oil', 'palmiye yağı'], ['rapeseed oil', 'kanola yağı'],
    ['cocoa butter', 'kakao yağı'], ['cocoa mass', 'kakao kitlesi'], ['cocoa powder', 'kakao tozu'], ['cocoa solids', 'kakao kuru maddesi'],
    ['skimmed milk powder', 'yağsız süt tozu'], ['whole milk powder', 'tam yağlı süt tozu'], ['milk powder', 'süt tozu'], ['whey powder', 'peynir altı suyu tozu'],
    ['modified starch', 'modifiye nişasta'], ['corn starch', 'mısır nişastası'], ['maize starch', 'mısır nişastası'], ['wheat flour', 'buğday unu'],
    ['natural flavouring', 'doğal aroma verici'], ['natural flavoring', 'doğal aroma verici'], ['natural flavours', 'doğal aromalar'], ['natural flavors', 'doğal aromalar'],
    ['raising agent', 'kabartıcı'], ['acidity regulator', 'asitlik düzenleyici'], ['emulsifier', 'emülgatör'], ['flavour enhancer', 'tat artırıcı'], ['flavor enhancer', 'tat artırıcı'],
    ['citric acid', 'sitrik asit'], ['ascorbic acid', 'askorbik asit'], ['sunflower lecithin', 'ayçiçeği lesitini'], ['soy lecithin', 'soya lesitini'],
    ['maltodextrin', 'maltodekstrin'], ['vanilla extract', 'vanilya özütü'], ['lemon juice', 'limon suyu'], ['tomato paste', 'domates salçası'],
    ['sugar', 'şeker'], ['sucre', 'şeker'], ['zucker', 'şeker'], ['zucchero', 'şeker'], ['azúcar', 'şeker'], ['açúcar', 'şeker'], ['sucrose', 'sakkaroz'], ['glucose', 'glikoz'], ['fructose', 'fruktoz'], ['dextrose', 'dekstroz'],
    ['salt', 'tuz'], ['sel', 'tuz'], ['salz', 'tuz'], ['sale', 'tuz'], ['water', 'su'], ['eau', 'su'], ['wasser', 'su'], ['acqua', 'su'], ['agua', 'su'],
    ['milk', 'süt'], ['lait', 'süt'], ['milch', 'süt'], ['latte', 'süt'], ['leche', 'süt'], ['leite', 'süt'], ['butter', 'tereyağı'], ['beurre', 'tereyağı'],
    ['flour', 'un'], ['farine', 'un'], ['mehl', 'un'], ['farina', 'un'], ['harina', 'un'], ['starch', 'nişasta'], ['amidon', 'nişasta'], ['oil', 'yağ'], ['huile', 'yağ'], ['olio', 'yağ'], ['aceite', 'yağ'],
    ['honey', 'bal'], ['miel', 'bal'], ['honig', 'bal'], ['miele', 'bal'], ['syrup', 'şurup'], ['sirop', 'şurup'], ['sirup', 'şurup'],
    ['wheat', 'buğday'], ['blé', 'buğday'], ['weizen', 'buğday'], ['trigo', 'buğday'], ['rice', 'pirinç'], ['riz', 'pirinç'], ['reis', 'pirinç'], ['arroz', 'pirinç'],
    ['oats', 'yulaf'], ['oat', 'yulaf'], ['avoine', 'yulaf'], ['hafer', 'yulaf'], ['corn', 'mısır'], ['mais', 'mısır'], ['maize', 'mısır'],
    ['yeast', 'maya'], ['levure', 'maya'], ['hefe', 'maya'], ['hazelnut', 'fındık'], ['hazelnuts', 'fındık'], ['noisette', 'fındık'], ['haselnuss', 'fındık'],
    ['almond', 'badem'], ['almonds', 'badem'], ['amande', 'badem'], ['peanut', 'yer fıstığı'], ['peanuts', 'yer fıstığı'], ['arachide', 'yer fıstığı'],
    ['cocoa', 'kakao'], ['cacao', 'kakao'], ['chocolate', 'çikolata'], ['chocolat', 'çikolata'], ['schokolade', 'çikolata'],
    ['sodium bicarbonate', 'sodyum bikarbonat'], ['baking soda', 'karbonat'], ['potato starch', 'patates nişastası'], ['potato', 'patates'],
    ['sesame seeds', 'susam'], ['sesame', 'susam'], ['sunflower seeds', 'ay çekirdeği'], ['tomato', 'domates'], ['onion', 'soğan'], ['garlic', 'sarımsak'],
    ['salted', 'tuzlu'], ['sugar syrup', 'şeker şurubu']
  ].sort((a, b) => b[0].length - a[0].length);

  function escapeRegExp(text) {
    return text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  }

  function translateWithDictionary(text) {
    let translated = String(text == null ? '' : text);
    let replacements = 0;
    DICTIONARY.forEach(([source, target]) => {
      const pattern = escapeRegExp(source).replace(/\\ /g, '\\s+');
      const expression = new RegExp('(^|[^\\p{L}])(' + pattern + ')(?=$|[^\\p{L}])', 'giu');
      translated = translated.replace(expression, (_match, prefix) => {
        replacements += 1;
        return prefix + target;
      });
    });
    return { text: translated, replacements };
  }

  function languageCode(value) {
    const match = String(value || '').trim().toLowerCase().match(/^([a-z]{2,3})(?:[-_:].*)?$/);
    return match ? match[1] : null;
  }

  function isValidBarcode(value) {
    return /^\d{8,14}$/.test(String(value == null ? '' : value).trim());
  }

  function isValidManualProduct(product, barcode) {
    return Boolean(product)
      && isValidBarcode(barcode)
      && String(product.barcode == null ? '' : product.barcode) === String(barcode)
      && String(product.name == null ? '' : product.name).trim().length > 0
      && product.attestedFood === true
      && product.verified === false;
  }

  function canCreateManualProduct(details) {
    const input = details || {};
    const lookup = input.activeLookup || {};
    const barcode = String(input.barcode == null ? '' : input.barcode).trim();
    return isValidBarcode(barcode)
      && barcode === String(input.activeBarcode == null ? '' : input.activeBarcode)
      && lookup.kind === 'not-found'
      && lookup.barcode === barcode
      && String(input.productName == null ? '' : input.productName).trim().length > 0
      && input.foodAttested === true
      && input.existingProduct !== true;
  }

  function detectSourceLanguage(text, product) {
    const metadata = product || {};
    const explicit = [metadata.lc, metadata.lang, metadata.language_code, metadata.languageCode]
      .map(languageCode).find(Boolean);
    const tags = Array.isArray(metadata.languages_tags) ? metadata.languages_tags : [];
    const tagged = tags.map((tag) => languageCode(tag)).find(Boolean);
    if (explicit) return explicit;
    if (tagged) return tagged;

    const source = String(text || '').toLocaleLowerCase();
    if (/[\u0400-\u04ff]/.test(source)) return 'ru';
    if (/[\u0600-\u06ff]/.test(source)) return 'ar';
    if (/[\u0370-\u03ff]/.test(source)) return 'el';
    if (/[\u3040-\u30ff]/.test(source)) return 'ja';
    if (/[\u4e00-\u9fff]/.test(source)) return 'zh';
    if (/[\uac00-\ud7af]/.test(source)) return 'ko';
    if (/[\u0590-\u05ff]/.test(source)) return 'he';
    if (/[\u0e00-\u0e7f]/.test(source)) return 'th';
    const normalized = normalizeText(source);
    if (/[ğışı]/i.test(source) || /\b(içindekiler|seker|şeker|tuz|bitkisel|bugday|buğday|aycicek|ayçiçek|sut|süt|yag|yağ|un|nisasta|nişasta)\b/i.test(source)) return 'tr';
    if (/\b(açúcar|acucar|óleo|oleo|água|agua|manteiga)\b/i.test(source)) return 'pt';

    const cues = {
      en: ['sugar', 'salt', 'water', 'vegetable oil', 'oil', 'flour', 'milk', 'butter', 'powder', 'syrup', 'starch', 'wheat', 'cocoa', 'chocolate'],
      fr: ['sucre', 'sel', 'eau', 'huile', 'farine', 'lait', 'beurre', 'poudre', 'chocolat', 'sirop', 'amidon'],
      de: ['zutaten', 'zucker', 'salz', 'wasser', 'öl', 'mehl', 'milch', 'butter', 'pulver', 'sirup', 'stärke'],
      es: ['ingredientes', 'azúcar', 'sal', 'agua', 'aceite', 'harina', 'leche', 'mantequilla', 'polvo', 'jarabe', 'almidón'],
      it: ['ingredienti', 'zucchero', 'sale', 'acqua', 'olio', 'farina', 'latte', 'burro', 'polvere', 'sciroppo', 'amido'],
      pt: ['ingredientes', 'açúcar', 'sal', 'água', 'óleo', 'farinha', 'leite', 'manteiga', 'pó', 'xarope', 'amido'],
      nl: ['ingredienten', 'suiker', 'zout', 'water', 'olie', 'meel', 'melk', 'boter', 'poeder', 'siroop', 'zetmeel'],
      pl: ['składniki', 'cukier', 'sól', 'woda', 'olej', 'mąka', 'mleko', 'masło', 'proszek', 'syrop', 'skrobia']
    };
    const matchesCue = (value, cue) => {
      const phrase = escapeRegExp(normalizeText(cue)).replace(/ /g, '\\s+');
      return new RegExp('(?:^|[^a-z0-9])' + phrase + '(?:$|[^a-z0-9])').test(value);
    };
    let bestLanguage = 'en';
    let bestScore = 0;
    Object.keys(cues).forEach((language) => {
      const score = cues[language].reduce((sum, cue) => sum + (matchesCue(normalized, cue) ? 1 : 0), 0);
      if (score > bestScore) {
        bestScore = score;
        bestLanguage = language;
      }
    });
    return bestLanguage;
  }

  const core = {
    normalizeText,
    stripIngredientPrefix,
    splitIngredientText,
    parsePercentSuffix,
    parseIngredients,
    attachOpenFoodFactsEstimates,
    ingredientPercent,
    formatTranslatedIngredients,
    formatLayerLabel,
    safeProductImageUrl,
    selectProductPhotoUrls,
    buildIngredientLayerFallback,
    ingredientLayerHeightFractions,
    buildIngredientCompositionLayers,
    ingredientCompositionHeightFractions,
    parsePackageQuantity,
    scaleNutrientsToPackage,
    buildNutritionLayers,
    nutritionLayerHeightFractions,
    classifyMaterial,
    translateWithDictionary,
    detectSourceLanguage,
    languageCode,
    isValidBarcode,
    isValidManualProduct,
    canCreateManualProduct
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = core;
  if (root) root.GidAnalizCore = core;
})(typeof globalThis !== 'undefined' ? globalThis : this);
