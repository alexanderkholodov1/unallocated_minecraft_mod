"""Plays the shipped game to its three endings on a desktop machine, all at once.

1. gradle build clientSmokeJar   (player JAR with the nested Fabric API modules, and the test helper)
2. author_template.py            (authors the world, walks it, and injects it into the player JAR)
3. gradle runClientSmoke -PcontractSmokePhase=route, once per ending, each in its own .tmp/smoke/client-<ending>
   (see RouteSmokeTest: every step is interrupted by quitting, falling, nonsense and standing still)

Usage: python scripts/local_play.py [--gradle PATH] [--skip-build] [--ending COMPLETE|POISON|CONSUMED]
Needs JAVA_HOME pointing to a Java 25 JDK. Never touches the player's own .minecraft.
"""
import argparse
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENDINGS = ('COMPLETE', 'POISON', 'CONSUMED')
RECEIPT = 'schemaVersion=1\ncontractVersion=1\nacceptedAt=2026-11-01T18\\:00\\:00Z\nmethod=TYPED\ntypedText=De acuerdo\n'


def run(command, **extra):
    print('>', ' '.join(str(part) for part in command), flush=True)
    subprocess.run(command, cwd=ROOT, check=True, **extra)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--gradle', default=os.environ.get('GRADLE', shutil.which('gradle') or 'gradle'))
    parser.add_argument('--skip-build', action='store_true', help='reuse the JAR already authored in build/libs')
    parser.add_argument('--ending', choices=ENDINGS, action='append', help='only this ending (repeatable)')
    args = parser.parse_args()
    if not os.environ.get('JAVA_HOME'):
        sys.exit('Set JAVA_HOME to a Java 25 JDK first')
    gradle = [args.gradle, '--console=plain', '-PsmokeApiVersion=none']
    if not args.skip_build:
        run(gradle + ['build', 'clientSmokeJar', '-x', 'test'])
        shutil.rmtree(ROOT / '.tmp/smoke/template', ignore_errors=True)
        run([sys.executable, 'scripts/author_template.py'], env={**os.environ, 'CI': 'true'})
    run(gradle + ['downloadAssets', 'clientSmokeJar', '-x', 'jar'])  # once, or the parallel games fight over the same files
    games = {}
    for ending in args.ending or ENDINGS:
        folder = ROOT / f'.tmp/smoke/client-{ending}'
        shutil.rmtree(folder, ignore_errors=True)
        (folder / 'unallocated').mkdir(parents=True)
        (folder / 'unallocated/contract.properties').write_text(RECEIPT, encoding='utf-8')
        log = open(folder / 'run.log', 'w', encoding='utf-8')
        games[ending] = subprocess.Popen(gradle + ['runClientSmoke', '-x', 'jar', '-x', 'downloadAssets', '-PcontractSmokePhase=route', f'-ProuteEndings={ending}', f'-PsmokeRun={ending}'],
                                         cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
    failed = False
    for ending, game in games.items():
        code = game.wait(); folder = ROOT / f'.tmp/smoke/client-{ending}'
        text = (folder / 'run.log').read_text(encoding='utf-8', errors='replace')
        steps = re.findall(r'UNALLOCATED route: .*', text)
        ok = code == 0 and f'ending {ending} reached' in text
        failed |= not ok
        print(f'{ending}: {"PASS" if ok else "FAIL"}  checks={len(steps)}  pictures={folder / "screenshots"}')
        if not ok:
            print('\n'.join('  ' + line for line in re.findall(r'.*(?:AssertionError|Exception|FAILED|went wrong).*', text)[:8]))
            print('  last:', steps[-1] if steps else 'nothing')
    sys.exit(failed)


if __name__ == '__main__':
    main()
