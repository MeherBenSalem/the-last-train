# creatures -> trainart: what creatures read from the carriage files (information; nothing left to do)

`creatures.train.TrainNav` samples floor and roof on a 0.5 grid from `boxes`, `dynamic` and `ladders`, so furniture is walked around by
itself. It logs an error at the first use if a carriage cannot be crossed. Optional: `nav.hide`, a list of `[x, y, z]` floor spots under a
table or bunk where a crawler (0.75 tall, 0.8 wide) fits. Without it crawlers wait in dark corners.
