---

paths:
  - "**/*.java"

---

# No Comments in Java

Do not write comments or comment blocks in Java files. This applies to every Java file in the workspace, in `src/main` and in `src/test`.

The only comment allowed is the `@author` block at the top of the class. The SPDX license header above the package line is also kept, because the source formatter requires it.

Everything else is a comment, and a review reports it:

- A Javadoc block on a class, a method, a field, or a constant that holds prose, such as `Returns the project that the order names.`
- A block comment, `/* ... */`.
- A line comment, `//`, on its own line or at the end of a line.
- A `TODO`, `FIXME`, or `XXX` marker.
- A section divider.

An exception is rare. An example is a comment that keeps the next developer from removing code that looks unnecessary but works around a defect in the portal. Such a comment usually holds only the ticket number, such as `// LPD-12345`. A review still reports each exception, and the author must give the reason in the PR. The reviewer then decides whether the comment stays.

The names of the class, the method, and the variables tell the reader what the code does. A comment does not change when the code changes, so it becomes wrong. When a reader needs a reason that the code cannot show, such as a workaround for a defect in the portal, put the reason in the commit message, the PR description, or a file under `specs/`.

## In a Review

Report each comment that the diff adds or changes as a finding under the Repo rules lens of `skills/one-review/criteria.md`. Give the file and the line. A comment that the diff only moves is also a finding, because the diff touches it.

Do not report a comment that the diff does not touch. The Java files hold older comments, and a separate cleanup removes them. Do not remove them in a PR for a different ticket.