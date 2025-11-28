# clj-dev-setup

Moderately opinionated development setup for Clojure.

## Installation

In `~/.clojure/deps.edn` put

```clojure
:clj-dev-setup {:exec-fn clj-dev-setup.core/entrypoint!
                :extra-deps {com.github.ivarref/clj-dev-setup {:local/root "<path-of-this-repo>"}}}
```

## Usage

```
clj -X:clj-dev-setup :f my.namespace/function
```

`my.namespace/function` will receive the same argument as `-X:clj-dev-setup`.

