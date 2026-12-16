(ns config.completion
  (:gen-class)
  (:require
   [clojure.string :as s]))

(def ^:private sub-actions
  {"config"     ["path" "init" "get" "set"]
   "plugin"     ["list" "path"]
   "clip"       ["copy" "paste"]
   "port"       ["list" "check" "kill"]
   "completion" ["bash" "zsh" "powershell"]
   "debug"      ["enabled" "disabled"]})

(defn extract-flag-names
  "Extract sorted CLI flags (`--long` and `-short`) from a `babashka.cli` spec map."
  [spec-map]
  (let [flags (reduce-kv
               (fn [acc k {:keys [alias]}]
                 (cond-> (conj acc (str "--" (name k)))
                   alias (conj (str "-" (name alias)))))
               #{"--help"}
               (or spec-map {}))]
    (vec (sort flags))))

(defn- cmd-flags-map
  [cli-args]
  (into {}
        (map (fn [{:keys [cmds spec]}]
               [(first cmds) (extract-flag-names spec)])
             cli-args)))

(defn generate-bash-completion
  "Generate a bash completion script for `tcl`."
  [{:keys [cmd-info cli-args external-plugins]}]
  (let [all-cmds    (distinct (concat (keys cmd-info) external-plugins))
        flags-map   (cmd-flags-map cli-args)
        top-words   (s/join " " (concat all-cmds ["-h" "--help" "-v" "--version"]))
        case-blocks (for [cmd all-cmds
                          :let [words (distinct (concat (get sub-actions cmd)
                                                        (get flags-map cmd ["--help"])))]]
                      (format "            %s)\n                COMPREPLY=( $(compgen -W \"%s\" -- \"${cur}\") )\n                return 0\n                ;;"
                              cmd
                              (s/join " " words)))]
    (str "# bash completion for tcl\n"
         "_tcl_completions() {\n"
         "    local cur prev cmd\n"
         "    COMPREPLY=()\n"
         "    cur=\"${COMP_WORDS[COMP_CWORD]}\"\n"
         "    if [[ ${COMP_CWORD} -eq 1 ]]; then\n"
         "        COMPREPLY=( $(compgen -W \"" top-words "\" -- \"${cur}\") )\n"
         "        return 0\n"
         "    fi\n"
         "    cmd=\"${COMP_WORDS[1]}\"\n"
         "    case \"${cmd}\" in\n"
         (s/join "\n" case-blocks) "\n"
         "    esac\n"
         "}\n"
         "complete -F _tcl_completions tcl\n")))

(defn- zsh-escape
  [s]
  (-> (str (or s ""))
      (s/replace "'" "'\\''")
      (s/replace ":" "\\:")))

(defn generate-zsh-completion
  "Generate a zsh completion script for `tcl`."
  [{:keys [cmd-info cli-args external-plugins]}]
  (let [flags-map  (cmd-flags-map cli-args)
        builtin-descs (for [[cmd desc] cmd-info]
                        (format "        '%s:%s'" cmd (zsh-escape desc)))
        plugin-descs  (for [p external-plugins]
                        (format "        '%s:external plugin'" p))
        all-cmds   (distinct (concat (keys cmd-info) external-plugins))
        sub-cases  (for [cmd all-cmds
                         :let [words (distinct (concat (get sub-actions cmd)
                                                       (get flags-map cmd ["--help"])))]]
                     (format "        %s)\n            _values '%s options' %s\n            ;;"
                             cmd
                             cmd
                             (s/join " " (map #(str "'" % "'") words))))]
    (str "#compdef tcl\n\n"
         "_tcl() {\n"
         "    local -a commands\n"
         "    commands=(\n"
         (s/join "\n" (concat builtin-descs plugin-descs)) "\n"
         "        '-h:Show help information'\n"
         "        '--help:Show help information'\n"
         "        '-v:Show version'\n"
         "        '--version:Show version'\n"
         "    )\n\n"
         "    if (( CURRENT == 2 )); then\n"
         "        _describe 'command' commands\n"
         "        return\n"
         "    fi\n\n"
         "    case \"${words[2]}\" in\n"
         (s/join "\n" sub-cases) "\n"
         "    esac\n"
         "}\n\n"
         "compdef _tcl tcl\n")))

(defn generate-powershell-completion
  "Generate a PowerShell completion script for `tcl`."
  [{:keys [cmd-info cli-args external-plugins]}]
  (let [all-cmds  (distinct (concat (keys cmd-info) external-plugins))
        flags-map (cmd-flags-map cli-args)
        top-list  (s/join ", " (map #(str "'" % "'") (concat all-cmds ["-h" "--help" "-v" "--version"])))
        map-rows  (for [cmd all-cmds
                        :let [words (distinct (concat (get sub-actions cmd)
                                                      (get flags-map cmd ["--help"])))
                              quoted (s/join ", " (map #(str "'" % "'") words))]]
                    (format "        '%s' = @(%s)" cmd quoted))]
    (str "# PowerShell completion for tcl\n"
         "Register-ArgumentCompleter -Native -CommandName tcl -ScriptBlock {\n"
         "    param($wordToComplete, $commandAst, $cursorPosition)\n"
         "    $tokens = $commandAst.CommandElements | ForEach-Object { $_.Extent.Text }\n"
         "    $topCommands = @(" top-list ")\n"
         "    $subCommands = @{\n"
         (s/join "\n" map-rows) "\n"
         "    }\n"
         "    if ($tokens.Count -le 1 -or ($tokens.Count -eq 2 -and $wordToComplete)) {\n"
         "        $topCommands | Where-Object { $_ -like \"$wordToComplete*\" } | ForEach-Object {\n"
         "            [System.Management.Automation.CompletionResult]::new($_, $_, 'ParameterValue', $_)\n"
         "        }\n"
         "    } elseif ($tokens.Count -ge 2) {\n"
         "        $cmd = $tokens[1]\n"
         "        if ($subCommands.ContainsKey($cmd)) {\n"
         "            $subCommands[$cmd] | Where-Object { $_ -like \"$wordToComplete*\" } | ForEach-Object {\n"
         "                [System.Management.Automation.CompletionResult]::new($_, $_, 'ParameterValue', $_)\n"
         "            }\n"
         "        }\n"
         "    }\n"
         "}\n")))

(defn run-completion
  "Print shell completion script for `bash`, `zsh`, or `powershell`."
  [{:keys [args]} data]
  (let [shell-name (some-> (first args) s/lower-case)
        script     (case shell-name
                     "bash"                (generate-bash-completion data)
                     "zsh"                 (generate-zsh-completion data)
                     ("powershell" "pwsh") (generate-powershell-completion data)
                     (throw (ex-info "Supported shells: bash, zsh, powershell. Usage: tcl completion <shell>"
                                     {:shell shell-name})))]
    (print script)
    (flush)))
