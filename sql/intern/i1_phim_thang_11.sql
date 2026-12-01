SELECT title, genre, release_date
FROM movies
WHERE release_date >= DATE '2026-11-01'
  AND release_date < DATE '2026-12-01'
ORDER BY release_date ASC, title ASC;
