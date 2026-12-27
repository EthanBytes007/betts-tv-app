"""python3 .github/release_test.py"""
from release import check

normal, early = {"version": "1.1.2", "versionCode": 100}, {"beta": {"version": "1.2.0-beta.1", "versionCode": 102}, "normal": {"version": "1.1.2", "versionCode": 103}}
for version, branch, code, before, fine in [
    ("1.2.0", "main", 104, early, True), ("1.1.3", "main", 104, early, True), ("1.2.0-beta.2", "beta", 104, early, True),
    ("1.2.0-beta.10", "beta", 104, early, True), ("1.2.0-beta.1", "beta", 101, {}, True),
    ("1.2.0", "beta", 104, early, False), ("1.1.2", "main", 104, early, False), ("1.1.2-beta.1", "beta", 104, early, False),
    ("1.2.0-beta.1", "beta", 104, early, False), ("1.2.0", "main", 103, early, False), ("1.2", "main", 104, early, False),
]:
    mistake = check(version, branch, code, normal, before)
    assert (mistake is None) == fine, (version, branch, code, mistake)
print("release checks work")
