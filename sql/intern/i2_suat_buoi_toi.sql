SELECT m.title, r.name AS room_name, s.start_time, s.available_seats
FROM showtimes s
JOIN movies m ON m.id = s.movie_id
JOIN rooms r ON r.id = s.room_id
WHERE EXTRACT(HOUR FROM s.start_time) BETWEEN 18 AND 23
  AND s.available_seats >= 1
ORDER BY s.start_time ASC, r.name ASC;
