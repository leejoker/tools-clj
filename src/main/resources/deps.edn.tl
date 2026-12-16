{:deps  {org.clojure/clojure                  {:mvn/version "1.12.8"}
         com.github.clj-easy/graal-build-time {:mvn/version "1.0.6"}}

 :paths   ["src/main/clojure" "src/main/java" "src/main/resources"]

 :aliases {:build     {:deps       {io.github.clojure/tools.build {:mvn/version "0.10.14"}}
                       :ns-default build}
           :cider-clj {:extra-deps {cider/cider-nrepl {:mvn/version "0.65.1"}}
                       :main-opts  ["-m" "nrepl.cmdline" "--middleware" "[cider.nrepl/cider-middleware]"]}}}
