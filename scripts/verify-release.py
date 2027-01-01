#!/usr/bin/env python3
"""Validate actual release artifacts; no credentials or remote publication."""
import hashlib
import json
import os
from pathlib import Path
import plistlib
import re
import subprocess
import sys
import zipfile

PACKAGE = 'com.ct106.placelog'
TEAM = 'U2NEAJ73J2'
# Public fingerprint of the certificate already used by the shipped Direct APK and Play AAB.
ANDROID_CERT = '713480fc3c21737d4653bc3b7e87c90086d55d428b4ced3cd9a6882928bfc7d4'


def require(ok, message):
    if not ok:
        raise ValueError(message)


def command(*args):
    p = subprocess.run([str(a) for a in args], text=True, stdout=subprocess.PIPE,
                       stderr=subprocess.STDOUT, check=False)
    require(p.returncode == 0, f'{Path(args[0]).name} verification failed: {p.stdout.strip()}')
    return p.stdout


def sha(path):
    h = hashlib.sha256()
    with Path(path).open('rb') as f:
        for block in iter(lambda: f.read(1024 * 1024), b''):
            h.update(block)
    return h.hexdigest()


def ios(archive, version, build):
    app = Path(archive) / 'Products/Applications/Placelog.app'
    expected = {PACKAGE, PACKAGE+'.widget', PACKAGE+'.watchkitapp', PACKAGE+'.watchkitapp.widget'}
    found = set()
    for p in app.rglob('Info.plist'):
        if p.parent.suffix not in ('.app', '.appex'):
            continue
        data = plistlib.loads(p.read_bytes())
        ident = data.get('CFBundleIdentifier')
        require(ident in expected, f'Unexpected executable bundle {ident}')
        require(ident not in found, f'Duplicate executable bundle {ident}')
        found.add(ident)
        require(data.get('CFBundleShortVersionString') == version and data.get('CFBundleVersion') == build,
                f'{ident}: expected {version}({build}), found {data.get("CFBundleShortVersionString")}({data.get("CFBundleVersion")})')
        sig = command('codesign', '-dv', '--verbose=4', p.parent)
        require(re.search(rf'^TeamIdentifier={TEAM}$', sig, re.M), f'{ident}: unexpected signing team')
        print(f'Verified {ident}: {version}({build})')
    require(found == expected, f'Archive omitted bundles: {expected-found}')


def varint(data, cursor):
    n = 0
    for shift in range(0, 70, 7):
        require(cursor < len(data), 'Truncated protobuf varint')
        byte = data[cursor]; cursor += 1
        n |= (byte & 127) << shift
        if byte < 128:
            return n, cursor
    raise ValueError('Invalid protobuf varint')


def fields(data):
    """Read AAPT2 XmlNode/XmlElement protobuf wire fields, not a substring guess."""
    cursor = 0
    while cursor < len(data):
        key, cursor = varint(data, cursor)
        number, wire = key >> 3, key & 7
        require(number > 0, 'Invalid protobuf field')
        if wire == 0:
            val, cursor = varint(data, cursor)
        elif wire == 2:
            length, cursor = varint(data, cursor)
            end = cursor + length
            require(end <= len(data), 'Truncated protobuf field')
            val = data[cursor:end]; cursor = end
        elif wire in (1, 5):
            length = 8 if wire == 1 else 4
            require(cursor + length <= len(data), 'Truncated protobuf fixed field')
            val = data[cursor:cursor+length]; cursor += length
        else:
            raise ValueError(f'Unsupported protobuf wire type {wire}')
        yield number, wire, val


def one(items, field):
    matches = [v for n, w, v in items if n == field and w == 2]
    require(len(matches) == 1, f'Expected exactly one field {field}')
    return matches[0]


def aab_identity(path):
    with zipfile.ZipFile(path) as z:
        require(z.testzip() is None, 'AAB failed CRC check')
        element = list(fields(one(list(fields(z.read('base/manifest/AndroidManifest.xml'))), 1)))
    require(one(element, 3) == b'manifest', 'AAB manifest element not found')
    attrs = {}
    for n,w,v in element:
        if (n,w)==(4,2):
            attr = list(fields(v))
            name = one(attr,2).decode()
            if name in ('package','versionCode','versionName'):
                require(name not in attrs, f'Duplicate manifest attribute {name}')
                attrs[name]=one(attr,3).decode()
    return attrs


def tool_paths(root):
    sdk = os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME')
    if not sdk:
        local=Path(root)/'android/local.properties'
        if local.is_file():
            for line in local.read_text().splitlines():
                if line.startswith('sdk.dir='):
                    sdk=line.split('=',1)[1].replace(r'\ ', ' ').replace(r'\:', ':'); break
    if not sdk: sdk=str(Path.home()/'Library/Android/sdk')
    versions = [p for p in (Path(sdk)/'build-tools').iterdir() if re.fullmatch(r'\d+(\.\d+)+',p.name) and (p/'apksigner').is_file() and (p/'aapt').is_file()]
    require(versions,'Android SDK build-tools not found')
    return max(versions,key=lambda p:tuple(map(int,p.name.split('.'))))


def android(apk, aab, version, build, root):
    sdk=tool_paths(root)
    out=command(sdk/'aapt','dump','badging',apk)
    match=re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'",out,re.M)
    require(match and match.groups()==(PACKAGE,build,version), 'Direct APK package or version mismatch')
    sig=command(sdk/'apksigner','verify','--verbose','--print-certs',apk)
    certs=re.findall(r'certificate SHA-256 digest: ([0-9a-fA-F]+)',sig)
    require([v.lower() for v in certs]==[ANDROID_CERT], 'Direct APK signing fingerprint mismatch')
    require('Verified using v2 scheme (APK Signature Scheme v2): true' in sig or 'Verified using v3 scheme (APK Signature Scheme v3): true' in sig, 'No supported APK v2/v3 signature')
    require(aab_identity(aab)=={'package':PACKAGE,'versionCode':build,'versionName':version},'Play AAB package or version mismatch')
    java=Path(command('/usr/libexec/java_home','-v21').strip())/'bin'
    # jarsigner returns zero even for unsigned jars; check explicit verification text and certificate.
    out=command(java/'jarsigner','-J-Duser.language=en','-J-Duser.country=US','-verify',aab)
    require('jar verified.' in out.lower() and 'jar is unsigned' not in out.lower(),'AAB is not verified')
    # JAR tooling may emit a warning for Gradle's self-signed upload certificate; require exact cert pin.
    out=command(java/'keytool','-J-Duser.language=en','-J-Duser.country=US','-printcert','-jarfile',aab)
    certs=re.findall(r'SHA256:\s*([0-9A-Fa-f:]+)',out)
    require([v.replace(':','').lower() for v in certs]==[ANDROID_CERT], 'Play AAB signing fingerprint mismatch')
    print(f'Verified Direct APK {PACKAGE} {version}({build}) SHA256={sha(apk)}')
    print(f'Verified Play AAB {PACKAGE} {version}({build}) SHA256={sha(aab)}')


def stage(src, dest, version, build):
    src,dest=Path(src),Path(dest)
    raw=src.read_text(); before=json.loads(raw)
    require('releaseNotes' in before and 'downloadUrl' in before,'Website metadata missing release notes / URL')
    require(int(build)>=before['versionCode'],'Website release versionCode would move backward')
    raw,n=re.subn(r'("versionCode"\s*:\s*)\d+',lambda m:m[1]+build,raw,count=1)
    require(n==1,'Missing versionCode')
    raw,n=re.subn(r'("versionName"\s*:\s*)"[^"]+"',lambda m:m[1]+json.dumps(version),raw,count=1)
    require(n==1,'Missing versionName')
    after=json.loads(raw)
    require(after=={**before,'versionCode':int(build),'versionName':version},'Unexpected metadata change')
    with dest.open('x') as f:f.write(raw)
    print(f'Staged {dest} (original releaseNotes unchanged)')


if __name__=='__main__':
    try:
        {'ios':ios,'android':android,'stage':stage}[sys.argv[1]](*sys.argv[2:])
    except (KeyError,TypeError,ValueError,OSError) as e:
        print(f'Release verification failed: {e}',file=sys.stderr)
        sys.exit(1)
