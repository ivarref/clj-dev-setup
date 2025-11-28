(ns clj-dev-setup.core
  (:require [clj-commons.pretty.repl :as pretty]
            [clj-reload.core :as reload]
            [clojure.java.io :as io]
            [clojure.string :as string]
            [clojure.tools.logging :as log]
            [clojure.walk :as walk]
            [nextjournal.beholder :as beholder]
            [nrepl.middleware.print]))

(set! *warn-on-reflection* true)

(defn- to-sorted-map [v]
  (walk/postwalk
    (fn [x]
      (if (map? x)
        (into (sorted-map) x)
        x))
    v))

(let [default-fn @#'clojure.core/pr-on]
  (alter-var-root #'nrepl.middleware.print/*print-fn*
                  (constantly
                    (fn [x printer]
                      (default-fn (try
                                    (to-sorted-map x)
                                    (catch Exception _
                                      x))
                                  printer)))))

(defonce reload-started (atom false))
(defonce file-watcher-started? (atom false))

(defn start-reload! [folders]
  (when (false? @reload-started)
    (reload/init
      {:dir    folders
       :output :quiet})
    (reset! reload-started true)))


(defn on-file-change [file-change-info]
  #_(try
      (when (and file-change-info
                 (string/includes? (str (get file-change-info :path))
                                   "resources")
                 (.exists (io/file "dev/user.clj")))
        (let [fil (io/file "dev/user.clj")]
          (.setLastModified fil (System/currentTimeMillis))))
      (catch Throwable t
        (log/error "setLastModified failed: " (ex-message t))))
  (try
    (reload/reload)
    (catch Throwable t
      (log/error "Reload failed: " (ex-message t)))))

(defn start-file-watcher! [folders]
  (when (false? @file-watcher-started?)
    (apply beholder/watch on-file-change folders)
    (reset! file-watcher-started? true)))

(defonce default-folders (->> ["src" "dev" "test" "resources" "test-resources"]
                              (filterv (fn [folder]
                                         (.exists (io/file folder))))))

(def ^:dynamic *omit-stacktrace-frames*
  ["aleph.*"
   "clj-http.*"
   "clj-reload.*"
   "clojure.*"
   "io.methvin.*"
   "java.*"
   "manifold.*"
   "nextjournal.*"
   "reitit.*"
   "ring.*"
   "sieppari.*"])

(defn init-pretty! []
  (pretty/install-pretty-exceptions)
  (alter-var-root
    #'clj-commons.format.exceptions/*default-frame-rules*
    (constantly (->> *omit-stacktrace-frames*
                     (mapcat (fn [regex]
                               [[:name regex :omit]
                                [:package regex :omit]]))
                     (vec)))))

(defn init!
  ([]
   (init! {}))
  ([{:keys [folders]
     :or   {folders default-folders}}]
   (if (= [] folders)
     (throw (ex-info ":folders is empty" {}))
     (do
       (try
         (init-pretty!)
         (start-reload! folders)
         (start-file-watcher! folders)
         (log/info "Watching folders:" folders)
         (catch Throwable t
           (log/error t "init! failed:" (ex-message t))))))))

(defn entrypoint! [opts]
  (init! opts)
  (let [f (or (:f opts) (:fn opts))]
    (log/info "dispatching to" f)
    (require (symbol (namespace f)))
    ((resolve f) opts)
    @(promise)))