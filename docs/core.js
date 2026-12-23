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

  function formatIngredientLabel(value) {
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

  function formatTextNumber(value) {
    return new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 2 }).format(value);
  }

  function buildIngredientTextSummary(entries, labels, isManual) {
    const source = Array.isArray(entries) ? entries : [];
    const displayLabels = Array.isArray(labels) ? labels : [];
    const rows = source.map((entry, index) => {
      const amount = ingredientPercent(entry);
      return {
        name: formatIngredientLabel(displayLabels[index] || (entry && entry.name)),
        percentage: amount ? amount.value : null,
        source: amount ? amount.source : 'missing'
      };
    });
    const declared = source.filter((entry) => ingredientPercent(entry)?.source === 'declared');
    const estimated = source.filter((entry) => ingredientPercent(entry)?.source === 'openfoodfacts-estimate');
    const unmeasured = source.filter((entry) => !ingredientPercent(entry));
    const quantifiedTotal = source.reduce((sum, entry) => sum + (ingredientPercent(entry)?.value || 0), 0);
    const declaredTotal = declared.reduce((sum, entry) => sum + (ingredientPercent(entry)?.value || 0), 0);
    const inconsistent = quantifiedTotal > 100 || (quantifiedTotal >= 100 && unmeasured.length > 0);
    const origin = isManual ? 'Kullanıcı girişinde' : 'Kaynak metinde';
    let note;

    if (!declared.length && !estimated.length) {
      note = `${origin} açıkça beyan edilmiş yüzde veya eşleşen Open Food Facts tahmini bulunmuyor; içerik oranları belirlenemiyor. Yüzdeler eşit dağıtılmadı.`;
    } else if (inconsistent) {
      const sources = estimated.length
        ? `${origin} beyanları ve Open Food Facts tahminleri`
        : `${origin} beyan edilen yüzdeler`;
      const estimateCaveat = estimated.length
        ? ' Open Food Facts tahminleri üretici tarafından doğrulanmış reçete değildir; besin tablosundan tekil içerik miktarı çıkarılmaz.'
        : '';
      note = `${sources} toplamı %${formatTextNumber(quantifiedTotal)} ile tutarlı değil. Her içerik için verilen değer olduğu gibi gösterilir; yüzdeler %100\'e normalize edilmedi.${estimateCaveat}`;
    } else if (estimated.length) {
      note = `Open Food Facts yüzdeleri tahmindir; üretici tarafından doğrulanmış reçete miktarı değildir. ${origin} açıkça beyan edilen yüzdeler önceliklidir; GıdAnaliz besin tablosundan tekil içerik miktarı çıkarmaz.`;
      if (unmeasured.length) {
        const names = rows.filter((row) => row.source === 'missing').map((row) => row.name).join(', ');
        const remainder = Math.max(0, 100 - quantifiedTotal);
        note += ` Yüzdesi bulunmayan içerikler (${names}) için tekil oran atanmadı; aritmetik kalan yaklaşık %${formatTextNumber(remainder)}\'dir ve katkı maddesi olduğu varsayılmaz.`;
      } else if (quantifiedTotal < 100) {
        note += ` Açıkça beyan edilen ve tahmin edilen yüzdeler toplamı yaklaşık %${formatTextNumber(quantifiedTotal)}; kalan pay kaynak verisinde tahmin edilmemiştir.`;
      } else {
        note += ' Mevcut yüzdeler reçete miktarını kanıtlamaz.';
      }
    } else if (unmeasured.length) {
      const names = rows.filter((row) => row.source === 'missing').map((row) => row.name).join(', ');
      const remainder = Math.max(0, 100 - declaredTotal);
      note = `${origin} açıkça beyan edilen yüzdeler korunur. Yüzdesi belirtilmeyen içerikler (${names}) için tekil oran atanmadı; aritmetik kalan yaklaşık %${formatTextNumber(remainder)}\'dir. Kalan pay belirli bir içeriğe veya katkı maddesine bağlanmaz.`;
    } else if (declaredTotal < 100) {
      note = `${origin} açıkça beyan edilen yüzdeler toplamı %${formatTextNumber(declaredTotal)}. Kalan yaklaşık %${formatTextNumber(100 - declaredTotal)} “bildirilmeyen kısım”dır; belirli bir içeriğe veya katkı maddesine bağlanmaz.`;
    } else {
      note = `${origin} açıkça beyan edilen içerik yüzdeleri olduğu gibi gösterilir; belirtilmeyen miktarlar uydurulmaz.`;
    }

    return { rows, note, quantifiedTotal, declaredTotal, hasEstimates: estimated.length > 0, inconsistent };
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

  function buildDeclaredIngredientPackageSummary(entries, labels, quantity, isManual) {
    const source = Array.isArray(entries) ? entries : [];
    const displayLabels = Array.isArray(labels) ? labels : [];
    const declaredIndices = source
      .map((entry, index) => ingredientPercent(entry)?.source === 'declared' ? index : -1)
      .filter((index) => index >= 0);
    if (!declaredIndices.length) return '';

    const declaredTotal = declaredIndices.reduce((sum, index) => sum + (ingredientPercent(source[index])?.value || 0), 0);
    const parsedQuantity = parsePackageQuantity(quantity);
    if (!parsedQuantity) {
      return 'İçerik yüzdeleri tam paket miktarına çevrilmedi; net gramaj açık biçimde okunamadı.';
    }
    if (parsedQuantity.unit !== 'g') {
      return 'İçerik yüzdeleri paketteki kütleye çevrilmedi; net miktar hacim olarak verilmiş ve yoğunluk bilgisi yok.';
    }
    if (declaredTotal > 100) {
      return 'Beyan edilen içerik yüzdeleri toplamı %100\'ü aşıyor; tam paket gramajları hesaplanmadı.';
    }

    const amounts = declaredIndices.map((index) => {
      const amount = parsedQuantity.amount * (ingredientPercent(source[index])?.value || 0) / 100;
      const name = formatIngredientLabel(displayLabels[index] || source[index].name);
      return `${name} ≈ ${formatTextNumber(amount)} g`;
    });
    const hasEstimates = source.some((entry) => ingredientPercent(entry)?.source === 'openfoodfacts-estimate');
    if (!hasEstimates && declaredTotal < 100) {
      const unmeasuredNames = source
        .map((entry, index) => !ingredientPercent(entry) ? formatIngredientLabel(displayLabels[index] || entry.name) : null)
        .filter(Boolean);
      const remainderLabel = unmeasuredNames.length
        ? `Yüzdesi belirtilmeyen içerikler (${unmeasuredNames.join(', ')})`
        : 'Bildirilmeyen kısım';
      const remainderAmount = parsedQuantity.amount * (100 - declaredTotal) / 100;
      amounts.push(`${remainderLabel} ≈ ${formatTextNumber(remainderAmount)} g`);
    }

    const caveat = hasEstimates
      ? ' Open Food Facts tahminleri bu paket gramı hesabına dahil edilmedi.'
      : ' Kalan miktar katkı maddesi varsayılmaz.';
    const origin = isManual ? 'Kullanıcı girişinde' : 'Kaynak metinde';
    return `${origin} açıkça beyan edilen yüzdelere göre tam ${formatTextNumber(parsedQuantity.amount)} g pakette: ${amounts.join('; ')}.${caveat}`;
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
    formatIngredientLabel,
    buildIngredientTextSummary,
    buildDeclaredIngredientPackageSummary,
    parsePackageQuantity,
    scaleNutrientsToPackage,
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
