(ns console.port
  (:gen-class)
  (:require
   [babashka.fs :as fs]
   [babashka.process :as p]
   [clojure.string :as s]
   [util.draw-table :as dt]))

(defn extract-port
  "Extract TCP port integer from an address token such as `0.0.0.0:8080` or `[::]:8080`."
  [addr]
  (when-let [[_ port-str] (re-matches #".*:(\d+)$" (s/trim (or addr "")))]
    (Long/parseLong port-str)))

(defn parse-ss-output
  "Parse `ss -ltnp` output into listening port maps."
  [text]
  (let [lines (->> (s/split-lines (or text ""))
                   (remove s/blank?)
                   rest)]
    (->> lines
         (keep (fn [line]
                 (let [cols (s/split (s/trim line) #"\s+")]
                   (when (>= (count cols) 4)
                     (let [local-addr (nth cols 3)
                           port       (extract-port local-addr)
                           proc-col   (when (> (count cols) 5)
                                        (s/join " " (subvec cols 5)))
                           proc-name  (second (re-find #"\(\(\"([^\"]+)\"" (or proc-col "")))
                           pid-str    (second (re-find #"pid=(\d+)" (or proc-col "")))]
                       (when port
                         {:proto   "TCP"
                          :address local-addr
                          :port    port
                          :pid     (when pid-str (Long/parseLong pid-str))
                          :process (or proc-name "-")}))))))
         vec)))

(defn parse-lsof-output
  "Parse `lsof -nP -iTCP -sTCP:LISTEN` output into listening port maps."
  [text]
  (let [lines (->> (s/split-lines (or text ""))
                   (remove s/blank?)
                   rest)]
    (->> lines
         (keep (fn [line]
                 (let [cols (s/split (s/trim line) #"\s+")]
                   (when (>= (count cols) 9)
                     (let [proc-name  (nth cols 0)
                           pid-str    (nth cols 1)
                           listen-idx (first (keep-indexed #(when (= %2 "(LISTEN)") %1) cols))
                           addr-col   (if (and listen-idx (pos? listen-idx))
                                        (nth cols (dec listen-idx))
                                        (nth cols 8))
                           port       (extract-port addr-col)]
                       (when port
                         {:proto   "TCP"
                          :address addr-col
                          :port    port
                          :pid     (when (re-matches #"\d+" pid-str) (Long/parseLong pid-str))
                          :process proc-name}))))))
         vec)))

(defn parse-netstat-output
  "Parse Windows `netstat -ano -p TCP` output into listening port maps."
  [text]
  (let [lines (->> (s/split-lines (or text ""))
                   (map s/trim)
                   (remove s/blank?))]
    (->> lines
         (keep (fn [line]
                 (let [cols (s/split line #"\s+")]
                   (when (and (>= (count cols) 5)
                              (= "TCP" (s/upper-case (nth cols 0)))
                              (= "LISTENING" (s/upper-case (nth cols 3))))
                     (let [local-addr (nth cols 1)
                           port       (extract-port local-addr)
                           pid-str    (last cols)]
                       (when port
                         {:proto   "TCP"
                          :address local-addr
                          :port    port
                          :pid     (when (re-matches #"\d+" pid-str) (Long/parseLong pid-str))
                          :process "-"}))))))
         vec)))

(defn filter-by-port
  "Filter parsed listening entries matching `port-num`."
  [entries port-num]
  (filterv #(= (:port %) port-num) entries))

(defn parse-port-number
  "Parse and validate a TCP port number (1-65535)."
  [s]
  (let [trimmed (s/trim (str (or s "")))]
    (if-not (re-matches #"\d+" trimmed)
      (throw (ex-info (str "Invalid port number: " s) {:port s}))
      (let [p (Long/parseLong trimmed)]
        (if (<= 1 p 65535)
          p
          (throw (ex-info (str "Port out of range (1-65535): " p) {:port p})))))))

(defn list-listening-ports
  "Query the OS for listening TCP ports and return parsed entries."
  []
  (cond
    (fs/windows?)
    (-> (p/shell {:out :string :err :string :continue true} "netstat" "-ano" "-p" "TCP")
        :out
        parse-netstat-output)

    (s/includes? (s/lower-case (or (System/getProperty "os.name") "")) "mac")
    (-> (p/shell {:out :string :err :string :continue true} "lsof" "-nP" "-iTCP" "-sTCP:LISTEN")
        :out
        parse-lsof-output)

    :else
    (if (fs/which "ss")
      (-> (p/shell {:out :string :err :string :continue true} "ss" "-ltnp")
          :out
          parse-ss-output)
      (if (fs/which "lsof")
        (-> (p/shell {:out :string :err :string :continue true} "lsof" "-nP" "-iTCP" "-sTCP:LISTEN")
            :out
            parse-lsof-output)
        (throw (ex-info "Neither 'ss' nor 'lsof' is available to inspect ports." {}))))))

(defn kill-pids!
  "Kill unique non-nil PIDs using taskkill on Windows or kill -9 on Unix."
  [pids]
  (let [unique-pids (->> pids (remove nil?) distinct vec)]
    (when (empty? unique-pids)
      (throw (ex-info "No PID available to kill (try running with elevated privileges)." {})))
    (doseq [pid unique-pids]
      (let [res (if (fs/windows?)
                  (p/shell {:out :string :err :string :continue true} "taskkill" "/F" "/PID" (str pid))
                  (p/shell {:out :string :err :string :continue true} "kill" "-9" (str pid)))]
        (if (zero? (:exit res))
          (println "Killed PID" pid)
          (throw (ex-info (str "Failed to kill PID " pid ": " (s/trim (str (:err res) (:out res))))
                          {:pid pid})))))))

(defn render-port-table
  "Render listening port entries as an ASCII table."
  [entries]
  (let [header ["Port" "Proto" "Address" "PID" "Process"]
        rows   (map (fn [{:keys [port proto address pid process]}]
                      [(str port) proto address (if pid (str pid) "-") (or process "-")])
                    (sort-by :port entries))]
    (dt/draw-table (dt/create-table header rows))))

(defn run-port
  "Handle `tcl port [list | <port> [-k] | kill <port>]`."
  [{:keys [opts args]}]
  (let [[arg1 arg2] args]
    (cond
      (or (nil? arg1) (= "list" arg1))
      (let [entries (list-listening-ports)]
        (if (empty? entries)
          (println "No listening TCP ports found.")
          (render-port-table entries)))

      (= "kill" arg1)
      (do
        (when (s/blank? arg2)
          (throw (ex-info "Port number is required. Usage: tcl port kill <port>" {})))
        (let [port-num (parse-port-number arg2)
              matches  (filter-by-port (list-listening-ports) port-num)]
          (if (empty? matches)
            (println "No listening process found on port" (str port-num "."))
            (kill-pids! (map :pid matches)))))

      (or (= "check" arg1) (re-matches #"\d+" arg1))
      (let [port-str (if (= "check" arg1) arg2 arg1)]
        (when (s/blank? port-str)
          (throw (ex-info "Port number is required. Usage: tcl port check <port>" {})))
        (let [port-num (parse-port-number port-str)
              matches  (filter-by-port (list-listening-ports) port-num)]
          (if (empty? matches)
            (println "Port" port-num "is not in use.")
            (do
              (render-port-table matches)
              (when (:kill opts)
                (kill-pids! (map :pid matches)))))))

      :else
      (throw (ex-info "Usage: tcl port [list | <port> [-k] | kill <port>]" {:args args})))))
