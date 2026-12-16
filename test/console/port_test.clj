(ns console.port-test
  (:require [clojure.test :refer [deftest is testing]]
            [console.port :as port]))

(deftest extract-port-test
  (is (= 8080 (port/extract-port "0.0.0.0:8080")))
  (is (= 8080 (port/extract-port "[::]:8080")))
  (is (= 5432 (port/extract-port "127.0.0.1:5432")))
  (is (= 3000 (port/extract-port "*:3000")))
  (is (nil? (port/extract-port "invalid"))))

(deftest parse-ss-output-test
  (let [sample (str "State  Recv-Q Send-Q Local Address:Port  Peer Address:Port Process\n"
                    "LISTEN 0      128    127.0.0.1:8080      0.0.0.0:*         users:((\"java\",pid=1234,fd=45))\n"
                    "LISTEN 0      511    [::]:3000           [::]:*            \n")
        parsed (port/parse-ss-output sample)]
    (is (= 2 (count parsed)))
    (is (= {:proto "TCP" :address "127.0.0.1:8080" :port 8080 :pid 1234 :process "java"}
           (first parsed)))
    (is (= {:proto "TCP" :address "[::]:3000" :port 3000 :pid nil :process "-"}
           (second parsed)))
    (is (= 1 (count (port/filter-by-port parsed 8080))))))

(deftest parse-lsof-output-test
  (let [sample (str "COMMAND   PID USER   FD   TYPE DEVICE SIZE/OFF NODE NAME\n"
                    "node    43210  boe   21u  IPv4 0x1234      0t0  TCP *:3000 (LISTEN)\n"
                    "python3  9988  boe    5u  IPv6 0x5678      0t0  TCP [::1]:8000 (LISTEN)\n")
        parsed (port/parse-lsof-output sample)]
    (is (= [{:proto "TCP" :address "*:3000" :port 3000 :pid 43210 :process "node"}
            {:proto "TCP" :address "[::1]:8000" :port 8000 :pid 9988 :process "python3"}]
           parsed))))

(deftest parse-netstat-output-test
  (let [sample (str "Active Connections\n\n"
                    "  Proto  Local Address          Foreign Address        State           PID\n"
                    "  TCP    0.0.0.0:8080           0.0.0.0:0              LISTENING       4567\n"
                    "  TCP    127.0.0.1:51234        127.0.0.1:8080         ESTABLISHED     8888\n")
        parsed (port/parse-netstat-output sample)]
    (is (= [{:proto "TCP" :address "0.0.0.0:8080" :port 8080 :pid 4567 :process "-"}]
           parsed))))

(deftest parse-port-number-test
  (is (= 80 (port/parse-port-number "80")))
  (is (= 65535 (port/parse-port-number "65535")))
  (is (thrown? clojure.lang.ExceptionInfo (port/parse-port-number "0")))
  (is (thrown? clojure.lang.ExceptionInfo (port/parse-port-number "70000")))
  (is (thrown? clojure.lang.ExceptionInfo (port/parse-port-number "abc"))))
