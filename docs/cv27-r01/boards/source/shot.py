import json,os
from playwright.sync_api import sync_playwright
os.makedirs('png',exist_ok=True)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/opt/pw-browsers/chromium-1243/chrome-linux64/chrome'); pg=b.new_page(viewport={'width':2200,'height':1400})
    pg.goto('file://'+os.path.abspath('all.html')); pg.wait_for_timeout(600)
    for n in json.load(open('names.json')): pg.locator('#'+n).screenshot(path=f'png/{n}.png')
    b.close()
