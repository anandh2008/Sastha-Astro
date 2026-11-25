// Copies src/index.html -> www/index.html (the folder Capacitor packs into the APK).
//
// src/index.html is NOT edited. The only addition is a tiny shim inside the built copy:
// Android WebView ignores window.print(), so the existing "Download PDF" button would do
// nothing in the APK. The shim hands window.print() to Android's print dialog
// (see android-patch/MainActivity.java); there you choose "Save as PDF".
// In a normal browser the shim does nothing and the original window.print() runs.
const fs = require('fs');
const path = require('path');

const root = __dirname;
const src = fs.readFileSync(path.join(root, 'src/index.html'), 'utf8');

const shim =
  '<script>(function(){var p=window.print;window.print=function(){' +
  'try{if(window.AndroidPrint){window.AndroidPrint.print(document.title||"Sastha Horoscope");return;}}catch(e){}' +
  'return p.apply(window,arguments);};})();</script>\n';

if (!/<\/head>/i.test(src)) throw new Error('</head> not found in src/index.html');
const out = src.replace(/<\/head>/i, () => shim + '</head>');

fs.mkdirSync(path.join(root, 'www'), { recursive: true });
fs.writeFileSync(path.join(root, 'www/index.html'), out);
console.log('built www/index.html (' + (out.length / 1024).toFixed(1) + ' KB)');
