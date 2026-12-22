#!/usr/bin/env python3
"""expand-poko.py <source directory...>
Writes out the equals, hashCode and toString that the Poko compiler plugin generates for @Poko classes: DotKt's kotc
runs no such plugin. Members a class declares itself are left alone, so a second run changes nothing. Run it again
after an upstream update."""
import pathlib, re, sys

def mask(s):
    """s with the contents of comments and strings blanked, at the same length."""
    blank = lambda m: re.sub(r'[^\n]', ' ', m[0])
    return re.sub(r'/\*.*?\*/|//[^\n]*|"(?:\\.|[^"\\\n])*"', blank, s, flags=re.S)

def close(s, i):
    """The index of the bracket that closes the one at i."""
    depth = 0
    for j in range(i, len(s)):
        if s[j] in '({[': depth += 1
        elif s[j] in ')}]':
            depth -= 1
            if depth == 0: return j
    raise ValueError('unbalanced')

def expand(s):
    done, at = [], len(s)
    while True:
        m = mask(s)
        at = m.rfind('@Poko\n', 0, at)
        if at < 0: return s, done
        head = re.compile(r'[^(]*?\bclass (\w+)[^(]*').match(m, at)
        name, start = head[1], head.end()
        end = close(m, start)
        props = re.findall(r'\b(?:val|var) (\w+)\s*:', m[start:end])
        indent = re.search(r'[^\n]*\Z', s[:at])[0]
        brace = re.compile(r'[^\n{]*').match(m, end + 1).end()
        body = m[brace:close(m, brace)] if brace < len(m) and m[brace] == '{' else ''
        first, rest = props[0], props[1:]
        members = {
            'equals': ['override fun equals(other: Any?): Boolean {', '    if (this === other) return true',
                       f'    return other is {name} &&'] + [f'        {p} == other.{p}' + (' &&' if p != props[-1] else '') for p in props] + ['}'],
            'hashCode': ['override fun hashCode(): Int {', f'    var result = {first}.hashCode()'] +
                        [f'    result = 31 * result + {p}.hashCode()' for p in rest] + ['    return result', '}'],
            'toString': [f'override fun toString(): String = "{name}(' + '" +'] +
                        [f'    "{p}=${p}' + (', " +' if p != props[-1] else ')"') for p in props],
        }
        new = [t for k, t in members.items() if not re.search(rf'^ {{{len(indent) + 4}}}override fun {k}\(', body, re.M)]
        if not new: continue
        text = '\n\n'.join('\n'.join(f'{indent}    {l}' for l in t) for t in new)
        note = f'{indent}    // DotKt: written out, as the Poko compiler plugin does not run (clr/scripts/expand-poko.py).\n'
        if body: i = s.rfind('\n', 0, brace + len(body)) + 1; s = s[:i] + '\n' + note + text + '\n' + s[i:]
        else: s = s[:brace].rstrip(' ') + ' {\n' + note + text + f'\n{indent}}}' + s[brace:]
        done.append(name)

for d in sys.argv[1:]:
    for f in sorted(pathlib.Path(d).rglob('*.kt')):
        s = f.read_text()
        n, done = expand(s)
        if done: f.write_text(n); print(f, *done)
