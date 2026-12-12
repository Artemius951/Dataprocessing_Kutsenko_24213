(ns task-c6)

;;;an empty route map
;;;it is enough to use either forward or backward part (they correspond to each other including shared reference to number of tickets)
;;;:forward is a map with route start point names as keys and nested map as values
;;;each nested map has route end point names as keys and route descriptor as values
;;;each route descriptor is a map (structure in fact) of the fixed structure where 
;;;:price contains ticket price
;;;and :tickets contains reference to tickets number
;;;:backward has the same structure but start and end points are reverted 
(def empty-map
  {:forward {},
   :backward {}})

(defn route
  "Add a new route (route) to the given route map
   route-map - route map to modify
   from - name (string) of the start point of the route
   to - name (string) of the end poiunt of the route
   price - ticket price
   tickets-num - number of tickets available"
  [route-map from to price tickets-num]
  (let [tickets (ref tickets-num :validator (fn [state] (>= state 0))),     ;reference for the number of tickets 
        orig-source-desc (or (get-in route-map [:forward from]) {}),
        orig-reverse-dest-desc (or (get-in route-map [:backward to]) {}),
        route-desc {:price price,                                            ;route descriptor
                    :tickets tickets},
        source-desc (assoc orig-source-desc to route-desc),
        reverse-dest-desc (assoc orig-reverse-dest-desc from route-desc)]
    (-> route-map
        (assoc-in [:forward from] source-desc)
        (assoc-in [:backward to] reverse-dest-desc))))

(defn dijkstra
  "Pure functional Dijkstra. Returns [path price] or nil."
  [route-map from to]
  (let [edges (:forward route-map)
        nodes (into (set (keys edges))
                    (mapcat keys (vals edges)))]
    (loop [dist {from 0}
           prev {}
           unvisited (conj nodes from)]
      (let [candidates (filter #(contains? dist %) unvisited)]
        (if (empty? candidates)
          nil
          (let [current (apply min-key dist candidates)]
            (if (= current to)
              (let [path (loop [p to acc '()]
                           (if (nil? p)
                             acc
                             (recur (get prev p) (conj acc p))))]
                [path (dist to)])
              (let [neighbors (get-in route-map [:forward current] {})
                    new-unvisited (disj unvisited current)
                    [new-dist new-prev]
                    (reduce
                     (fn [[d p] [nbr {:keys [price tickets]}]]
                       (let [new-price (+ (dist current) price)]
                         (if (and (pos? @tickets)
                                  (contains? new-unvisited nbr)
                                  (or (not (contains? d nbr))
                                      (< new-price (d nbr))))
                           [(assoc d nbr new-price)
                            (assoc p nbr current)]
                           [d p])))
                     [dist prev]
                     neighbors)]
                (recur new-dist new-prev new-unvisited)))))))))

(defn route-exists?
  "Checks whether a directed route exists, ignoring ticket availability."
  [route-map from to]
  (loop [pending [from]
         visited #{}]
    (if (empty? pending)
      false
      (let [current (first pending)
            remaining (rest pending)]
        (cond
          (= current to) true
          (contains? visited current) (recur remaining visited)
          :else (recur (concat remaining
                               (keys (get-in route-map [:forward current] {})))
                       (conj visited current)))))))

(def restarts (atom 0))
(def transaction-calls (atom 0))

(defn book-tickets
  "Tries to book tickets and decrement appropriate references in route-map atomically
   returns map with either :price (for the whole route) and :path (a list of destination names) keys 
          or with :error key that indicates that booking is impossible due to lack of tickets"
  [route-map from to]
  (if (= from to)
    {:path '(), :price 0}
    (do
      (swap! transaction-calls inc)
      (dosync
       ;;replace with your mechanism to monitor a number of transaction restarts
       (swap! restarts inc)
       (if-let [[path price] (dijkstra route-map from to)]
         (do
           (doseq [[a b] (partition 2 1 path)]
             (let [t (:tickets (get-in route-map [:forward a b]))]
               (ensure t)
               (alter t dec)))
           {:path (rest path), :price price})
         (if (route-exists? route-map from to)
           {:error :no-tickets}
           {:error :no-route}))))))

;;;cities
(def spec1 (-> empty-map
               (route "City1" "Capital"    200 5)
               (route "Capital" "City1"    250 5)
               (route "City2" "Capital"    200 5)
               (route "Capital" "City2"    250 5)
               (route "City3" "Capital"    300 3)
               (route "Capital" "City3"    400 3)
               (route "City1" "Town1_X"    50 2)
               (route "Town1_X" "City1"    150 2)
               (route "Town1_X" "TownX_2"  50 2)
               (route "TownX_2" "Town1_X"  150 2)
               (route "TownX_2" "City2"    50 3)
               (route "City2" "TownX_2"    150 3)
               (route "City2" "Town2_3"    50 2)
               (route "Town2_3" "City2"    150 2)
               (route "Town2_3" "City3"    50 3)
               (route "City3" "Town2_3"    150 2)))

(defn booking-future [route-map from to init-delay loop-delay]
  (future 
    (Thread/sleep init-delay) 
    (loop [bookings []]
      (Thread/sleep loop-delay)
      (let [booking (book-tickets route-map from to)]
        (if (:error booking)
          bookings
          (recur (conj bookings booking)))))))

(defn print-bookings [name ft]
  (println (str name ":") (count ft) "bookings")
  (doseq [booking ft]
    (println "price:" (:price booking) "path:" (:path booking))))

(defn run []
  ;;try to tune timeouts in order to all the customers gain at least one booking 
  (reset! restarts 0)
  (reset! transaction-calls 0)
  (let [f1 (booking-future spec1 "City1" "City3" 0   1000),
        f2 (booking-future spec1 "City1" "City2" 100 1000),
        f3 (booking-future spec1 "City2" "City3" 200 1000)]
    (print-bookings "City1->City3:" @f1)
    (print-bookings "City1->City2:" @f2)
    (print-bookings "City2->City3:" @f3)
    (println "Total transaction (re-)starts:" @restarts)
    (println "STM retries:" (- @restarts @transaction-calls))
    ;;replace with you mechanism to monitor a number of transaction restarts
    ;;(println "Total (re-)starts:" @booking.impl/transact-cnt)
    ))
