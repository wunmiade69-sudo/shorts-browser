#!/usr/bin/env python3
"""Bundle 66-book KJV corpus at release build; zero Node.js dependencies.
Source: https://github.com/aruljohn/Bible-kjv (MIT repository, KJV public domain US).
Always fail the build on incomplete/corrupt downloads rather than ship a partial Bible.
"""
import json
import os
import pathlib
import time
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / 'android/app/src/main/assets/scripture/kjv'
BOOKS = json.loads((DEST / 'books.json').read_text())
BASE = 'https://raw.githubusercontent.com/aruljohn/Bible-kjv/master/'
TOTAL_VERSES = 31102

def check_book(data, spec):
    if data.get('book') != spec['name']:
        raise ValueError('Book title mismatch: '+spec['name'])
    chapters = data.get('chapters')
    if not isinstance(chapters, list) or len(chapters) != spec['chapters']:
        raise ValueError('Incomplete chapter list: '+spec['name'])
    count = 0
    for c, chapter in enumerate(chapters, 1):
        if str(chapter.get('chapter')) != str(c):
            raise ValueError('Wrong chapter index: '+spec['name'])
        verses=chapter.get('verses',[])
        if not verses:raise ValueError('Empty chapter: '+spec['name'])
        for i,verse in enumerate(verses,1):
            if str(verse.get('verse')) != str(i) or not isinstance(verse.get('text'),str) or not verse['text'].strip():
                raise ValueError('Corrupt verse: '+spec['name'])
            count+=1
    return count

def download(url):
    for attempt in range(3):
        try:
            req=urllib.request.Request(url,headers={'User-Agent':'ShortsBrowser-KJV-Release/1.0'})
            with urllib.request.urlopen(req,timeout=40) as response:
                payload=response.read(1024*1024+1)
            if not 100<len(payload)<1024*1024:raise ValueError('Book outside size limits')
            return json.loads(payload)
        except Exception:
            if attempt==2:raise
            time.sleep(attempt+1)

def main():
    if len(BOOKS)!=66:raise ValueError('Must contain 66 KJV book entries')
    allverses=0
    for spec in BOOKS:
        path=DEST/spec['file']
        if path.exists():
            try:
                data=json.loads(path.read_text(encoding='utf-8'))
                count=check_book(data,spec)
            except Exception:
                path.unlink();data=None
        else:data=None
        if data is None:
            data=download(BASE+spec['file'])
            count=check_book(data,spec)
            temporary=path.with_suffix('.tmp')
            temporary.write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')),encoding='utf-8')
            os.replace(temporary,path)
        allverses+=count
        print(spec['name'],count,'verses',flush=True)
    if allverses!=TOTAL_VERSES:
        raise ValueError('KJV verse total mismatch: '+str(allverses))
    print(f'Complete offline KJV ready: {len(BOOKS)} books, 1189 chapters, {allverses} verses')

if __name__=='__main__':main()
