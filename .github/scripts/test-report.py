#!/usr/bin/env python3
"""Sums up the last run of the unit tests and compares the failures by name with the known ones.

    python3 .github/scripts/test-report.py [--only os|app] [--slow N]

Ends with 1 when a test fails that is not in known-test-failures.txt, when a known one was not run at all, or when a module has no results.
Known failures stay failures: they are listed, never hidden. One that passes now is named, so that it can leave the list.
"""
import argparse
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
MODULES = {
    "Dashboard (:os)": "os/build/test-results/testDebugUnitTest",
    "Receiver (:app)": "app/build/test-results/testGithubDebugUnitTest",
}


def read(folder):
    for path in sorted(glob.glob(os.path.join(folder, "*.xml"))):
        for case in ET.parse(path).getroot().iter("testcase"):
            bad = case.find("failure") if case.find("failure") is not None else case.find("error")
            # A run on one of several Android versions ends in its number.
            name = re.sub(r"\[\d+\]$", "", case.get("name"))
            yield (
                case.get("classname").rsplit(".", 1)[-1] + "." + name,
                case.get("classname").rsplit(".", 1)[-1] + "." + case.get("name"),
                "failed" if bad is not None else "skipped" if case.find("skipped") is not None else "passed",
                (bad.get("message") or bad.get("type") or "").splitlines()[:1] if bad is not None else [],
                float(case.get("time") or 0),
            )


def main():
    args = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    args.add_argument("--root", default=ROOT, help="the project, for tests of this script")
    args.add_argument("--only", choices=("os", "app"), help="one of the two modules")
    args.add_argument("--slow", type=int, default=5, help="how many of the slowest tests to name")
    args = args.parse_args()
    with open(os.path.join(HERE, "known-test-failures.txt"), encoding="utf-8") as file:
        known = {line.strip() for line in file if line.strip() and not line.startswith("#")}

    wrong = False
    seen = set()
    failed = set()
    for title, folder in MODULES.items():
        if args.only and not folder.startswith(args.only + "/"):
            continue
        runs = list(read(os.path.join(args.root, folder)))
        if not runs:
            print(f"{title}: no results in {folder}")
            wrong = True
            continue
        count = {what: sum(run[2] == what for run in runs) for what in ("passed", "failed", "skipped")}
        print(f"{title}: {len(runs)} run, {count['passed']} passed, {count['failed']} failed, {count['skipped']} skipped")
        seen |= {run[0] for run in runs}
        for test, run, what, message, _ in runs:
            if what == "failed":
                failed.add(test)
                print(f"  {'known' if test in known else 'NEW  '}  {run}" + (f"  ({message[0][:140]})" if message and test not in known else ""))
        for run in runs:
            if run[2] == "skipped":
                print(f"  skipped  {run[1]}")
        for run in sorted(runs, key=lambda it: -it[4])[: args.slow]:
            print(f"  {run[4]:6.1f} s  {run[1]}")

    new = failed - known
    # They are all in the receiver.
    gone = known - seen if args.only != "os" else set()
    print(f"\nFailing tests: {len(failed)}, of them known {len(failed & known)}, new {len(new)}")
    for test in sorted((known & seen) - failed):
        print(f"passes now, take it off the list: {test}")
    for test in sorted(gone):
        print(f"on the list but not run: {test}")
    return 1 if wrong or new or gone else 0


if __name__ == "__main__":
    sys.exit(main())
