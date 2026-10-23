#!/usr/bin/env python3
"""Validate content indexes and every bundled Quran ayah; optionally require complete KJV."""
import argparse,json,pathlib
from prepare_kjv import check_book
ROOT=pathlib.Path(__file__).resolve().parents[1] / 'android/app/src/main/assets'

def validate(complete=False):
    quran=ROOT/'quran'
    index=json.loads((quran/'index.json').read_text())
    assert len(index)==114
    total=0
    for n,spec in enumerate(index,1):
        assert spec['number']==n and spec['ayahCount']>0
        file=json.loads((quran/'surahs'/f'{n}.json').read_text())
        assert file['number']==n and file['name']==spec['name']
        assert len(file['ayahs'])==spec['ayahCount']
        assert all(isinstance(v,str) and len(v.strip())>1 for v in file['ayahs'])
        total+=len(file['ayahs'])
    assert total==6236,total
    folder=ROOT/'scripture/kjv'
    books=json.loads((folder/'books.json').read_text())
    assert len(books)==66 and sum(x['chapters'] for x in books)==1189
    found=0;verses=0
    for entry in books:
        p=folder/entry['file']
        if p.is_file():
            found+=1;verses+=check_book(json.loads(p.read_text()),entry)
    if complete:
        assert found==66,(found,'of 66 KJV files')
        assert verses==31102,(verses,'KJV verses')
    reading=ROOT/'reading'
    hymn_counts={}
    for filename,language in [('hymns-en.json','English'),('hymns-yo.json','Yoruba')]:
        corpus=json.loads((reading/filename).read_text(encoding='utf-8'))
        hymns=corpus.get('hymns')
        assert corpus.get('language')==language and isinstance(hymns,list) and len(hymns)>=8
        ids=[];titles=[]
        for item in hymns:
            assert isinstance(item.get('id'),int) and item['id']>0
            assert isinstance(item.get('title'),str) and item['title'].strip()
            assert isinstance(item.get('author'),str) and item['author'].strip()
            stanzas=item.get('stanzas')
            assert isinstance(stanzas,list) and len(stanzas)>=2
            assert all(isinstance(line,str) and len(line.strip())>4 for line in stanzas)
            ids.append(item['id']);titles.append(item['title'])
        assert len(set(ids))==len(ids) and len(set(titles))==len(titles)
        hymn_counts[language]=len(hymns)
    print(f'Quran: 114 surahs, {total} ayahs. KJV: {found}/66 full book files, {verses} verses; 66-book index present. Hymns: {hymn_counts["English"]} English, {hymn_counts["Yoruba"]} Yoruba.')
if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--complete-kjv',action='store_true');args=parser.parse_args()
    validate(args.complete_kjv)
