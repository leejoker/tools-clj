(ns config.cli-spec
  (:gen-class)
  (:require
   [babashka.cli :as cli]
   [config.completion :as completion]
   [config.config-cmd :refer [run-config]]
   [config.debug-control :refer [debug-control]]
   [config.project-template :refer [create-project]]
   [config.upgrade :refer [run-upgrade]]
   [console.clip :refer [run-clip]]
   [console.eol :refer [run-eol]]
   [console.kill :refer [run-kill]]
   [console.ls :refer [list-current-path-files]]
   [console.ocr :refer [run-ocr]]
   [console.port :refer [run-port]]
   [console.rm :refer [run-rm]]
   [plugins.change-jetbrains-path :refer [run-cjp]]
   [plugins.loader :as loader]
   [plugins.pkg :refer [pkg-run]]
   [util.git :refer [clone-repo]]
   [util.os :refer [app-version]]))

(def cmd-info
  {"new"        "create clojure project"
   "config"     "manage config (.tclrc): path, init, get <k>, set <k> <v>"
   "cjp"        "change paths in idea.properties"
   "clone"      "clone repository from git url"
   "debug"      "debug enabled/disabled"
   "list"       "list files in current path"
   "pkg"        "package management with scoop on windows and brew on others"
   "rm"         "remove files or directories"
   "kill"       "kill process by name"
   "ocr"        "ocr image via local tesseract or llm"
   "eol"        "change file eol, just like dos2unix"
   "plugin"     "manage external plugins (tcl-<name>)"
   "clip"       "copy to or paste from system clipboard"
   "port"       "inspect or kill processes listening on TCP ports"
   "completion" "generate shell completion script (bash, zsh, powershell)"
   "upgrade"    "check for or install latest tcl release from GitHub"})

(def new-spec
  {:group-id    {:alias  :g
                 :desc   "project groupId (e.g. com.example)"
                 :coerce :string}
   :jdk-version {:alias  :j
                 :desc   "JDK version (e.g. 11, 17, 21)"
                 :coerce :string}
   :remote      {:alias  :r
                 :desc   "fetch templates from remote repository instead of bundled resources"
                 :coerce :boolean}})

(def config-spec
  {:force {:alias  :f
           :desc   "overwrite existing config on init"
           :coerce :boolean}})

(def list-spec
  {:all            {:alias  :a
                    :desc   "list all files include hidden files"
                    :coerce :boolean}
   :filename-asc   {:alias  :fa
                    :desc   "sort files by filename ascending"
                    :coerce :boolean}
   :filename-desc  {:alias  :fd
                    :desc   "sort files by filename descending"
                    :coerce :boolean}
   :create-asc     {:alias  :ca
                    :desc   "sort files by createtime ascending"
                    :coerce :boolean}
   :create-desc    {:alias  :cd
                    :desc   "sort files by createtime descending"
                    :coerce :boolean}
   :type-file      {:alias  :tf
                    :desc   "sort files by type ascending"
                    :coerce :boolean}
   :type-directory {:alias  :td
                    :desc   "sort files by type descending"
                    :coerce :boolean}
   :size-asc       {:alias  :sa
                    :desc   "sort files by size ascending"
                    :coerce :boolean}
   :size-desc      {:alias  :sd
                    :desc   "sort files by size descending"
                    :coerce :boolean}
   :modify-asc     {:alias  :ma
                    :desc   "sort files by moditime ascending"
                    :coerce :boolean}
   :modify-desc    {:alias  :md
                    :desc   "sort files by moditime descending"
                    :coerce :boolean}})

(def pkg-spec
  {:self-install {:alias  :si
                  :desc   "install package manager, scoop on windows and brew on unix"
                  :coerce :boolean}
   :unregistry   {:alias  :un
                  :desc   "unregistry shims"
                  :coerce :boolean}
   :list         {:alias  :l
                  :desc   "list all installed packages"
                  :coerce :boolean}
   :install      {:alias :i
                  :desc  "install package, tcl pkg -i <package_name>"}
   :update       {:alias :u
                  :desc  "update package, tcl pkg -u <package_name>"}
   :remove       {:alias :r
                  :desc  "remove package, tcl pkg -r <package_name>"}
   :clean        {:alias  :c
                  :desc   "clean cache and old version"
                  :coerce :boolean}})

(def eol-spec
  {:type      {:alias  :t
               :desc   "target eol type, example: --type LF/CRLF"
               :coerce :string}
   :extension {:alias  :x
               :desc   "file extension, example: txt"
               :coerce :string}
   :hidden    {:alias  :h
               :desc   "available to change hidden dir and file"
               :coerce :boolean}})

(def ocr-spec
  {:type     {:alias  :t
              :desc   "ocr backend: local, ollama, openai, or deepseek"
              :coerce :string}
   :stdout   {:alias  :o
              :desc   "print ocr result to stdout instead of copying to clipboard"
              :coerce :boolean}
   :model    {:alias  :m
              :desc   "override configured vision model name"
              :coerce :string}
   :base-url {:alias  :u
              :desc   "override configured LLM base URL"
              :coerce :string}})

(def clip-spec
  {:notify {:alias  :n
            :desc   "use native popup library when copying"
            :coerce :boolean}})

(def port-spec
  {:kill {:alias  :k
          :desc   "kill processes listening on the specified port"
          :coerce :boolean}})

(def upgrade-spec
  {:check  {:alias  :c
            :desc   "check for updates without downloading"
            :coerce :boolean}
   :force  {:alias  :f
            :desc   "reinstall even if already on latest version"
            :coerce :boolean}
   :repo   {:alias  :r
            :desc   "GitHub repository (owner/name)"
            :coerce :string}
   :output {:alias  :o
            :desc   "target file path to write downloaded binary"
            :coerce :string}})

(declare cli-args known-commands)

(defn- completion-context
  []
  {:cmd-info         cmd-info
   :cli-args         cli-args
   :external-plugins (mapv :name (loader/discover-plugins known-commands))})

(def cli-args
  [{:cmds ["new"]
    :fn   create-project :spec new-spec}
   {:cmds ["config"]
    :fn   run-config :spec config-spec}
   {:cmds ["cjp"]
    :fn   run-cjp}
   {:cmds ["clone"]
    :fn   clone-repo}
   {:cmds ["debug"]
    :fn   debug-control}
   {:cmds ["list"]
    :fn   list-current-path-files :spec list-spec}
   {:cmds ["pkg"]
    :fn   pkg-run :spec pkg-spec}
   {:cmds ["rm"]
    :fn   run-rm}
   {:cmds ["kill"]
    :fn   run-kill}
   {:cmds ["ocr"]
    :fn   run-ocr :spec ocr-spec}
   {:cmds ["eol"]
    :fn   run-eol :spec eol-spec}
   {:cmds ["plugin"]
    :fn   #(loader/run-plugin % known-commands)}
   {:cmds ["clip"]
    :fn   run-clip :spec clip-spec}
   {:cmds ["port"]
    :fn   run-port :spec port-spec}
   {:cmds ["completion"]
    :fn   #(completion/run-completion % (completion-context))}
   {:cmds ["upgrade"]
    :fn   run-upgrade :spec upgrade-spec}])

(def known-commands
  (set (map #(first (:cmds %)) cli-args)))

(defn show-help
  [spec]
  (when (seq (:spec spec))
    (cli/format-opts (merge spec {:order (vec (keys (:spec spec)))}))))

(defn print-help
  "Prints help information for commands."
  ([]
   (println (str "tcl " (app-version)))
   (println "Usage: tcl <command> [options]")
   (println)
   (println "Global options:")
   (println "  -h, --help      Show help information")
   (println "  -v, --version   Show version")
   (println)
   (println "Commands:")
   (doseq [[cmd desc] cmd-info]
     (println (format "  %-12s %s" cmd desc)))
   (let [plugins (loader/discover-plugins known-commands)]
     (when (seq plugins)
       (println)
       (println "External plugins:")
       (doseq [{:keys [name path]} plugins]
         (println (format "  %-12s %s" name path))))))
  ([cmd]
   (if (nil? cmd)
     (print-help)
     (if-let [cmd-spec (first (filter #(= cmd (first (:cmds %))) cli-args))]
       (do
         (println (str "tcl " cmd " - " (get cmd-info cmd "")))
         (println (str "Usage: tcl " cmd " [options]"))
         (when-let [opts-str (show-help {:spec (:spec cmd-spec)})]
           (println)
           (println "Options:")
           (println opts-str)))
       (println "Unknown command:" cmd)))))
 