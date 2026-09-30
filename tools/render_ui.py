import asyncio,json,mimetypes,base64
from pathlib import Path
from playwright.async_api import async_playwright
from PIL import Image,ImageDraw
R=Path(__file__).resolve().parents[1]
async def main():
 async with async_playwright() as p:
  browser=await p.chromium.launch(executable_path='/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
  page=await browser.new_page(viewport={'width':390,'height':844},device_scale_factor=3)
  css=(R/'ui/prototype/style.css').read_text()
  js=(R/'ui/prototype/main.js').read_text()
  for asset in list((R/'ui/art').glob('*.svg'))+list((R/'brand').glob('*.png')):
   rel=('../art/'+asset.name) if asset.suffix=='.svg' else '../../brand/'+asset.name
   uri='data:'+mimetypes.guess_type(str(asset))[0]+';base64,'+base64.b64encode(asset.read_bytes()).decode()
   js=js.replace(rel,uri)
  html='<html lang="fa" dir="rtl"><meta charset="utf-8"><style>'+css+'</style><body><div class="standalone"><div id="phone" class="phone"></div></div><script>'+js+'</script></body></html>'
  await page.set_content(html,wait_until='load')
  manifest=json.loads((R/'ui/screen_manifest.json').read_text()); checks=[]
  for item in manifest:
   await page.evaluate('(id)=>render(pages.find(p=>p.id===id))',item['id'])
   await page.evaluate('document.fonts.ready');await page.wait_for_timeout(100)
   await page.locator('#phone').screenshot(path=str(R/'ui/screens'/item['file']))
   dims=await page.evaluate('({width:document.querySelector(".phone").offsetWidth,height:document.querySelector(".phone").offsetHeight,horizontalOverflow:document.querySelector(".content").scrollWidth>document.querySelector(".content").clientWidth,imagesLoaded:[...document.images].every(x=>x.complete&&x.naturalWidth>0)})')
   checks.append({'screen':item['id'],**dims})
  await page.set_content((R/'android/engine/src/test/resources/fixtures/button.html').read_text())
  await page.locator('#generate').click();await page.wait_for_timeout(180)
  generated=await page.locator('#audio').get_attribute('href')
  checks.append({'fixture':'simple_button','generatedLink':generated,'passed':generated=='https://cdn.example.com/generated.mp3?token=fixture'})
  await browser.close();(R/'validation/ui_browser_checks.json').write_text(json.dumps(checks,indent=2))
  for start in range(0,len(manifest),9):
   subset=manifest[start:start+9];canvas=Image.new('RGB',(1230,2850),'#060d17');d=ImageDraw.Draw(canvas)
   d.text((32,20),f'NAVASO / UI SYSTEM / {start+1:02d}-{start+len(subset):02d}',fill='#43e6c5')
   for n,it in enumerate(subset):
    im=Image.open(R/'ui/screens'/it['file']).convert('RGB').resize((370,801),Image.Resampling.LANCZOS)
    x=30+(n%3)*407;y=70+(n//3)*922
    canvas.paste(im,(x,y));d.text((x,y+817),f'{it["index"]:02d} / {it["id"]}',fill='#c4d4e5')
   canvas.save(R/'ui'/f'overview_{start//9+1:02d}.jpg',quality=92)
  print('Rendered',len(manifest),'screens. Overflow:',sum(x.get('horizontalOverflow',False) for x in checks),'missing images:',sum(not x.get('imagesLoaded',True) for x in checks),'button passed:',checks[-1]['passed'])
asyncio.run(main())
