(ns clj-dev-setup.core
  (:require [bling.banner :as banner]
            [bling.fonts.ansi-shadow :as ansi-shadow]
            [clj-commons.pretty.repl :as pretty]
            [clj-reload.core :as reload]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.pprint :as pprint]
            [clojure.string :as string]
            [clojure.tools.logging :as log]
            [clojure.walk :as walk]
            [nextjournal.beholder :as beholder]
            [nrepl.middleware.print])
  (:import (java.util Locale)
           (java.util.regex Pattern)))

(set! *warn-on-reflection* true)

(defonce font-ansi-shadow ansi-shadow/ansi-shadow)

(defn thousand-separator
  [x]
  (-> (String/format Locale/GERMANY "%,d" (to-array [x]))
      (string/replace "." "_")))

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


(defn clear-screen []
  (print "\033[3J")                                         ;; clear scrollback
  (flush)
  (print "\033[H")                                          ;; move cursor to top left of the screen
  (flush)
  (print "\033[2J")                                         ;; clear whole screen without moving the cursor
  (flush))

(defn show-banner [banner]
  (when banner
    (println
      (banner/banner
        {:font               font-ansi-shadow
         :text               banner
         :gradient-direction (rand-nth
                               [:to-left
                                :to-top
                                :to-bottom
                                :to-right])
         :gradient-colors    (rand-nth
                               [[:yellow :purple]
                                [:orange :purple]
                                [:red :magenta]
                                [:green :blue]
                                [:cool :warm]])}))))

(defonce given-opts (atom {}))
(declare dispatch-f!)

(defn on-file-change [{:keys [banner]} file-change-info]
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
    (clear-screen)
    (show-banner banner)
    (reload/reload)
    (when (true? (:relaunch @given-opts))
      (dispatch-f! (:f @given-opts) (dissoc @given-opts :f)))
    (catch Throwable t
      (log/error "Reload failed: " (ex-message t)))))

(defn start-file-watcher! [{:keys [folders] :as config}]
  (when (false? @file-watcher-started?)
    (apply beholder/watch (fn [change] (on-file-change config change)) folders)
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
                     (mapv (fn [regex] (Pattern/compile regex)))
                     (mapcat (fn [regex]
                               [[:name regex :omit]
                                [:package regex :omit]]))
                     (vec)))))

(defn init!
  ([]
   (init! {}))
  ([{:keys [folders banner]
     :or   {folders default-folders}}]
   (if (= [] folders)
     (throw (ex-info ":folders is empty" {}))
     (do
       (try
         (init-pretty!)
         (start-reload! folders)
         (start-file-watcher! {:folders folders
                               :banner  banner})
         (log/info "Watching folders:" folders)
         (catch Throwable t
           (log/error t "init! failed:" (ex-message t))))))))

(defn x-to-f [x]
  (when x
    (let [edn-map (edn/read-string (slurp "deps.edn"))
          f (get-in edn-map [:aliases (keyword (name x)) :exec-fn])]
      f)))

(defn x-to-args [x]
  (when x
    (let [edn-map (edn/read-string (slurp "deps.edn"))
          args (get-in edn-map [:aliases (keyword (name x)) :exec-args])]
      args)))

(defn dispatch-f! [f opts]
  (let [start-ms (System/currentTimeMillis)]
    (log/info "Dispatching to" f)
    (require (symbol (namespace f)))
    (try
      ((resolve f) opts)
      (let [diff-ms (- (System/currentTimeMillis)
                       start-ms)]
        (log/info "Dispatch fn executed in" (thousand-separator diff-ms) "ms"))
      (catch Throwable t
        (log/error t "Dispatch crashed:" (ex-message t))))))

(defn entrypoint! [opts]
  (clear-screen)
  (init! opts)
  (let [f (or (:f opts)
              (:fn opts)
              (x-to-f (:x opts)))
        opts' (merge opts
                     (x-to-args (:x opts))
                     {:f f})]
    (reset! given-opts opts')
    (show-banner (get opts :banner))
    (dispatch-f! f opts')
    (if (true? (:relaunch @given-opts))
      (log/info "Waiting for file changes ... Will re-launch dispatch function on change.")
      (log/info "Waiting for file changes. Dispatch function will not be re-launched."))
    @(promise)))