#!/usr/bin/env python3
"""
Updates src/main/java/com/progressionplanner/RequirementData.java with the newest quest and diary requirements.

Run it from the plugin's folder when new quests have come out (after RuneLite itself knows them):

    python3 tools/update_quest_data.py

(or, with a copy of Quest Helper you already have: python3 tools/update_quest_data.py path/to/quest-helper)
(or, to make the same data again from a known Quest Helper commit: python3 tools/update_quest_data.py --commit <hash>)

It downloads the Quest Helper plugin (github.com/Zoinkwiz/quest-helper, BSD 2-Clause) into a temporary folder,
reads every quest's, miniquest's and achievement diary's skill requirements, combat level, quest points and
prerequisite quests (and whether a prerequisite only has to be started) from it, and
writes RequirementData.java again, with the Quest Helper commit it used in its comment (so the data can be made
again exactly with --commit). The release order of the quests already in the list is kept; new quests are
added at the end, because new quests are the newest. It then prints what changed. Check the changes, then run
./gradlew build.

Needs Python 3 and git, and an internet connection.
"""
import os
import re
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
TARGET = os.path.join(HERE, '..', 'src', 'main', 'java', 'com', 'progressionplanner', 'RequirementData.java')
REPO = 'https://github.com/Zoinkwiz/quest-helper'

# Known gaps and fixes in Quest Helper's data: (key -> changes). Keep these when updating.
EXTRA_SKILLS = {'LUMBRIDGE_EASY': {'AGILITY': (10, True)}}
NOT_MINIQUEST = {'DADDYS_HOME'}

SKILL = r'new SkillRequirement\(\s*Skill\.([A-Z]+)\s*,\s*(\d+)\s*(?:,\s*(true|false))?'
QUEST = r'new QuestRequirement\(\s*QuestHelperQuest\.([A-Z0-9_]+)\s*,\s*QuestState\.([A-Z_]+)'
PREREQ_STATES = ('FINISHED', 'IN_PROGRESS', 'STARTED')
COMBAT = r'new CombatLevelRequirement\(\s*(\d+)\s*\)'
QUEST_POINTS = r'new QuestPointRequirement\(\s*(\d+)\s*\)'


def closing(text, start, open_char, close_char):
	depth = 0
	for i in range(start, len(text)):
		if text[i] == open_char:
			depth += 1
		elif text[i] == close_char:
			depth -= 1
			if depth == 0:
				return i
	return len(text) - 1


def method_body(source, name):
	i = source.find(name + '()')
	if i < 0:
		return None
	j = source.find('{', i)
	return source[j:closing(source, j, '{', '}') + 1]


def without_or(text):
	"""Leaves out 'this OR that' requirements: either one is enough, so neither is a hard requirement."""
	while True:
		m = re.search(r'new (?:ComplexRequirement|Conditions)\(\s*LogicType\.OR', text)
		if not m:
			return text
		end = closing(text, text.index('(', m.start()), '(', ')')
		text = text[:m.start()] + 'null' + text[end + 1:]


def account_branch(text, ironman):
	"""Keeps the ironman or the normal branch of 'if (...ironman...) { } else { }'."""
	while True:
		m = re.search(r'if\s*\(([^{;]*?ronman[^{;]*?)\)\s*\{', text)
		if not m:
			return text
		b1 = m.end() - 1
		e1 = closing(text, b1, '{', '}')
		if_block = text[b1 + 1:e1]
		else_block = ''
		end = e1 + 1
		em = re.match(r'\s*else\s*\{', text[e1 + 1:])
		if em:
			b2 = e1 + 1 + em.end() - 1
			e2 = closing(text, b2, '{', '}')
			else_block = text[b2 + 1:e2]
			end = e2 + 1
		keep_if = (not ironman) if '!' in m.group(1) else ironman
		text = text[:m.start()] + (if_block if keep_if else else_block) + text[end:]


def extract(body, source):
	"""Skills, prerequisite quests (with their state: FINISHED, or started), combat level and quest points."""
	skills = {}
	quests = []
	other = {'combat': 0, 'qp': 0}

	def add(skill, level, boost):
		level = int(level)
		if skill not in skills or skills[skill][0] < level:
			skills[skill] = (level, boost == 'true')

	def scan(text):
		for s, l, b in re.findall(SKILL, text):
			add(s, l, b)
		for q, state in re.findall(QUEST, text):
			if state in PREREQ_STATES:
				quests.append((q, state == 'FINISHED'))
		for level in re.findall(COMBAT, text):
			other['combat'] = max(other['combat'], int(level))
		for points in re.findall(QUEST_POINTS, text):
			other['qp'] = max(other['qp'], int(points))

	scan(body)
	for ident in re.findall(r'(?:\.add\(|,\s*|asList\(\s*)([a-z]\w*)\s*(?=[,)])', body):
		m = re.search(r'\b' + ident + r'\s*=\s*(new (?:SkillRequirement|QuestRequirement|CombatLevelRequirement|'
			r'QuestPointRequirement)\([^;]*);', source)
		if m:
			scan(m.group(1))
	return skills, quests, other['combat'], other['qp']


def read_quest_helper(root):
	base = os.path.join(root, 'src', 'main', 'java', 'com', 'questhelper')
	enum = open(os.path.join(base, 'questinfo', 'QuestHelperQuest.java')).read()
	varbits = open(os.path.join(base, 'questinfo', 'QuestVarbits.java')).read()
	files = {}
	for folder, _, names in os.walk(os.path.join(base, 'helpers')):
		for name in names:
			if name.endswith('.java'):
				files.setdefault(name[:-5], os.path.join(folder, name))

	entries = {}
	for m in re.finditer(r'^\t([A-Z0-9_]+)\(new (\w+)\(\),\s*(Quest\.([A-Z0-9_]+)(?:\.getId\(\))?|"([^"]+)")'
		r'([^;]*?)QuestDetails\.Type\.([A-Z_0-9]+)', enum, re.M | re.S):
		name, cls, _, quest, display, rest, kind = m.groups()
		if kind == 'ACHIEVEMENT_DIARY':
			key = name
		elif kind in ('F2P', 'P2P', 'MINIQUEST') and quest:
			key = quest
		else:
			continue
		skills, iron, quests, combat, qp = {}, {}, [], 0, 0
		path = files.get(cls)
		source = open(path).read() if path else ''
		body = method_body(source, 'getGeneralRequirements') if source else None
		if body:
			for call in re.findall(r'\b(\w+)\(\);', body):
				extra = method_body(source, 'void ' + call)
				if extra:
					body += extra
			skills, quests, combat, qp = extract(without_or(account_branch(body, False)), source)
			iron, iron_quests, iron_combat, iron_qp = extract(without_or(account_branch(body, True)), source)
			quests += iron_quests
			combat = max(combat, iron_combat)
			qp = max(qp, iron_qp)
		varbit = None
		vm = re.search(r'QuestVarbits\.(\w+)', rest)
		if vm and kind == 'ACHIEVEMENT_DIARY':
			idm = re.search(vm.group(1) + r'\(VarbitID\.(\w+)\)', varbits)
			varbit = idm.group(1) if idm else None
		entries[name] = dict(key=key, kind=kind, display=display, varbit=varbit, skills=skills, iron=iron,
			quests=quests, combat=combat, qp=qp)

	# Quests split into parts (Recipe for Disaster) become one item; prerequisites become item keys
	keys = {name: e['key'] for name, e in entries.items()}
	items = {}
	for name, e in entries.items():
		item = items.setdefault(e['key'], dict(kind=e['kind'], display=e['display'], varbit=e['varbit'],
			skills={}, iron={}, prereqs={}, combat=0, qp=0))
		item['combat'] = max(item['combat'], e['combat'])
		item['qp'] = max(item['qp'], e['qp'])
		for field in ('skills', 'iron'):
			for s, (level, boost) in e[field].items():
				if s not in item[field] or item[field][s][0] < level:
					item[field][s] = (level, boost)
		# A prerequisite that must be finished anywhere counts as finished; otherwise starting it is enough
		for q, finished in e['quests']:
			if q in keys and keys[q] != e['key']:
				item['prereqs'][keys[q]] = item['prereqs'].get(keys[q], False) or finished
	for key, extra in EXTRA_SKILLS.items():
		if key in items:
			for field in ('skills', 'iron'):
				for s, value in extra.items():
					items[key][field].setdefault(s, value)
	return items


def prereq_text(prereqs):
	"""Prerequisite quest keys; "~" after a key means it only has to be started."""
	return ' '.join(k + ('' if finished else '~') for k, finished in sorted(prereqs.items()))


def skill_text(skills):
	return ' '.join('%s:%d%s' % (s, l, 'b' if b else '') for s, (l, b) in sorted(skills.items()))


def old_data(text):
	order = re.findall(r'"([A-Z0-9_]+)"', text[text.find('RELEASE_ORDER'):])
	lines = {}
	for m in re.finditer(r'^\t\t(?:quest\(Quest\.([A-Z0-9_]+)|diary\("([^"]+)").*$', text, re.M):
		lines[m.group(1) or m.group(2)] = m.group(0).strip().rstrip(',')
	return order, lines


def commit_of(folder):
	"""The Quest Helper commit in a folder, or None when it is not a git checkout."""
	try:
		return subprocess.run(['git', '-C', folder, 'rev-parse', 'HEAD'], check=True, capture_output=True,
			text=True).stdout.strip()
	except (subprocess.CalledProcessError, FileNotFoundError):
		return None


def with_commit(text, commit):
	"""Writes the Quest Helper commit used into RequirementData's class comment: replaces the line when it is there,
	adds it at the end of the comment when it is not (and adds a comment when the class has none)."""
	newline = '\r\n' if '\r\n' in text else '\n'
	line = ' * Quest Helper commit: %s' % (commit or 'unknown (not a git checkout)')
	existing = re.compile(r'^[ \t]*\* Quest Helper commit: [^\r\n]*', re.M)
	if existing.search(text):
		return existing.sub(lambda m: line, text, count=1)
	declaration = re.search(r'^(?:@\w+[^\r\n]*\r?\n)*(?:public\s+)?(?:final\s+)?class\s+RequirementData\b', text, re.M)
	if not declaration:
		sys.exit('Could not find "class RequirementData" to write the Quest Helper commit to')
	before = text[:declaration.start()]
	end = before.rstrip().rfind('*/')
	if end >= 0 and before[end:].strip() == '*/':
		# The class comment ends right above the class: add the line before its " */"
		start_of_line = before.rfind('\n', 0, end) + 1
		return (text[:start_of_line] + ' *' + newline + line + newline + text[start_of_line:])
	comment = '/**' + newline + line + newline + ' */' + newline
	return text[:declaration.start()] + comment + text[declaration.start():]


def main():
	if not os.path.exists(TARGET):
		sys.exit('Run this from the plugin folder: RequirementData.java not found at ' + TARGET)
	old_text = open(TARGET).read()
	order, old_lines = old_data(old_text)

	args = sys.argv[1:]
	pinned = None
	if '--commit' in args:
		i = args.index('--commit')
		if i + 1 >= len(args):
			sys.exit('--commit needs a Quest Helper commit hash')
		pinned = args[i + 1]
		del args[i:i + 2]

	if args:
		items = read_quest_helper(args[0])
		commit = commit_of(args[0])
	else:
		with tempfile.TemporaryDirectory() as tmp:
			qh = tmp + '/qh'
			if pinned:
				print('Downloading Quest Helper at commit %s...' % pinned)
				subprocess.run(['git', 'init', '-q', qh], check=True)
				subprocess.run(['git', '-C', qh, 'fetch', '-q', '--depth', '1', REPO, pinned], check=True)
				subprocess.run(['git', '-C', qh, 'checkout', '-q', 'FETCH_HEAD'], check=True)
			else:
				print('Downloading Quest Helper...')
				subprocess.run(['git', 'clone', '-q', '--depth', '1', REPO, qh], check=True)
			items = read_quest_helper(qh)
			commit = commit_of(qh)
	print('Quest Helper commit: %s' % (commit or 'unknown'))

	quests = sorted(k for k, v in items.items() if v['kind'] != 'ACHIEVEMENT_DIARY')
	diaries = [k for k, v in items.items() if v['kind'] == 'ACHIEVEMENT_DIARY']
	lines = []
	for key in quests:
		v = items[key]
		iron = '' if v['iron'] == v['skills'] else skill_text(v['iron'])
		miniquest = v['kind'] == 'MINIQUEST' and key not in NOT_MINIQUEST
		lines.append('quest(Quest.%s, %s, %s, "%s", "%s", "%s", %d, %d)' % (key,
			'false' if v['kind'] == 'F2P' else 'true', 'true' if miniquest else 'false', skill_text(v['skills']), iron,
			prereq_text(v['prereqs']), v['combat'], v['qp']))
	for key in diaries:
		v = items[key]
		iron = '' if v['iron'] == v['skills'] else skill_text(v['iron'])
		lines.append('diary("%s", VarbitID.%s, "%s", "%s", "%s", %d, %d)' % (v['display'], v['varbit'],
			skill_text(v['skills']), iron, prereq_text(v['prereqs']), v['combat'], v['qp']))

	# New quests (not miniquests) go at the end of the release order
	new_order = [k for k in order if k in items]
	for key in quests:
		if key not in new_order and items[key]['kind'] != 'MINIQUEST':
			new_order.append(key)

	order_lines = []
	current = '\t\t'
	for key in new_order:
		piece = '"%s", ' % key
		if len((current + piece).replace('\t', '    ')) > 118:
			order_lines.append(current.rstrip())
			current = '\t\t'
		current += piece
	order_lines.append(current.rstrip().rstrip(','))

	start = old_text.index('	static final List<Requirements.Item> ITEMS = List.of(')
	end = old_text.index('	private static Requirements.Item quest(')
	new_text = (old_text[:start]
		+ '	static final List<Requirements.Item> ITEMS = List.of(\n'
		+ ',\n'.join('\t\t' + line for line in lines) + ');\n\n'
		+ '	/**\n	 * Quests in the order they came out (the OSRS Wiki\'s quest numbers), for the list in '
		+ '"Quests" and "Diaries".\n	 */\n'
		+ '	static final List<String> RELEASE_ORDER = List.of(\n' + '\n'.join(order_lines) + ');\n\n'
		+ old_text[end:])
	new_text = with_commit(new_text, commit)
	open(TARGET, 'w').write(new_text)

	_, new_lines = old_data(new_text)
	added = [k for k in new_lines if k not in old_lines]
	removed = [k for k in old_lines if k not in new_lines]
	changed = [k for k in new_lines if k in old_lines and new_lines[k] != old_lines[k]]
	print('Quests and diaries: %d (%d new, %d changed, %d removed)' % (len(new_lines), len(added), len(changed),
		len(removed)))
	for title, keys in (('New', added), ('Changed', changed), ('Removed', removed)):
		for key in keys:
			print('  %s: %s' % (title, key))
	if added:
		print('New quests were added at the end of the release order. Check their place on the wiki\'s list.')
	print('Done. Now run: ./gradlew build')


if __name__ == '__main__':
	main()
