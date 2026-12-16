(ns config.upgrade-test
  (:require [clojure.test :refer [deftest is testing]]
            [config.upgrade :as upgrade]))

(deftest parse-semver-test
  (is (= [0 0 2] (upgrade/parse-semver "0.0.2")))
  (is (= [1 2 3] (upgrade/parse-semver "v1.2.3")))
  (is (= [1 2 0] (upgrade/parse-semver "v1.2-rc1")))
  (is (nil? (upgrade/parse-semver "unknown"))))

(deftest newer-version-test
  (is (true? (upgrade/newer-version? "0.0.2" "v0.0.3")))
  (is (true? (upgrade/newer-version? "0.0.2" "0.1.0")))
  (is (false? (upgrade/newer-version? "0.0.2" "v0.0.2")))
  (is (false? (upgrade/newer-version? "0.1.0" "v0.0.9")))
  (is (nil? (upgrade/newer-version? "unknown" "v0.0.3"))))

(deftest platform-asset-name-test
  (is (= "tcl-linux-amd64" (upgrade/platform-asset-name "Linux" "amd64")))
  (is (= "tcl-darwin-arm64" (upgrade/platform-asset-name "Mac OS X" "aarch64")))
  (is (= "tcl-windows-amd64.exe" (upgrade/platform-asset-name "Windows 11" "amd64")))
  (is (nil? (upgrade/platform-asset-name "FreeBSD" "amd64"))))

(deftest select-release-asset-test
  (let [release {:assets [{:name "tcl-linux-amd64" :browser_download_url "https://example.com/linux"}
                          {:name "tcl-darwin-arm64" :browser_download_url "https://example.com/mac"}]}]
    (is (= "https://example.com/linux"
           (:browser_download_url (upgrade/select-release-asset release "tcl-linux-amd64"))))
    (is (nil? (upgrade/select-release-asset release "tcl-windows-amd64.exe")))))
