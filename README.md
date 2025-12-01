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
clojure -X:test:clj-dev-setup :x test :relaunch true :banner '"very test"'
```

where `test` is the local alias you want to execute. The `exec-fn` in `:x` will receive
the same arguments as what you pass to `clj-dev-setup.core/entrypoint!`.

