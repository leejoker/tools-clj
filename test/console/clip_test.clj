(ns console.clip-test
  (:require [clojure.test :refer [deftest is testing]]
            [console.clip :as clip]))

(deftest detect-copy-cmd-test
  (testing "macOS and Windows"
    (is (= ["pbcopy"] (clip/detect-copy-cmd "Mac OS X" (constantly nil) (constantly nil))))
    (is (= ["cmd" "/c" "clip"] (clip/detect-copy-cmd "Windows 11" (constantly nil) (constantly nil)))))

  (testing "Linux Wayland vs X11"
    (is (= ["wl-copy"]
           (clip/detect-copy-cmd "Linux" #{"wl-copy" "xclip"} {"WAYLAND_DISPLAY" "wayland-0"})))
    (is (= ["xclip" "-selection" "clipboard"]
           (clip/detect-copy-cmd "Linux" #{"wl-copy" "xclip"} (constantly nil))))
    (is (= ["xsel" "--clipboard" "--input"]
           (clip/detect-copy-cmd "Linux" #{"xsel"} (constantly nil))))
    (is (= ["wl-copy"]
           (clip/detect-copy-cmd "Linux" #{"wl-copy"} (constantly nil))))
    (is (nil? (clip/detect-copy-cmd "Linux" (constantly nil) (constantly nil))))))

(deftest detect-paste-cmd-test
  (testing "macOS and Windows"
    (is (= ["pbpaste"] (clip/detect-paste-cmd "Mac OS X" (constantly nil) (constantly nil))))
    (is (= ["powershell" "-NoProfile" "-Command" "Get-Clipboard"]
           (clip/detect-paste-cmd "Windows 11" (constantly nil) (constantly nil)))))

  (testing "Linux Wayland vs X11"
    (is (= ["wl-paste" "--no-newline"]
           (clip/detect-paste-cmd "Linux" #{"wl-paste" "xclip"} {"WAYLAND_DISPLAY" "wayland-0"})))
    (is (= ["xclip" "-selection" "clipboard" "-o"]
           (clip/detect-paste-cmd "Linux" #{"xclip"} (constantly nil))))
    (is (= ["xsel" "--clipboard" "--output"]
           (clip/detect-paste-cmd "Linux" #{"xsel"} (constantly nil))))
    (is (nil? (clip/detect-paste-cmd "Linux" (constantly nil) (constantly nil))))))
