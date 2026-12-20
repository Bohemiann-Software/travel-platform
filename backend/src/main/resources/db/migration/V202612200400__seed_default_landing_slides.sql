-- The three slides the opening page always showed are now rows an admin can edit or delete.
-- They are added only while there are no slides yet. The pictures come with the website (/landing/...).
INSERT INTO landing_slides (badge, title, body, image_url, image_alt, cta_label, cta_link, display_order, active)
SELECT 'Flight + stay', 'Book the flight and the hotel in one go',
       'Pick a place, pick your dates. We show the flight, the stay and the distance from the airport to your bed on one map.',
       '/landing/aurora-lofoten.jpg', 'Red fishing huts on the rocks of the Lofoten islands under the northern lights',
       'Log in to start', '/login', 1, TRUE
WHERE NOT EXISTS (SELECT 1 FROM landing_slides);

INSERT INTO landing_slides (badge, title, body, image_url, image_alt, cta_label, cta_link, display_order, active)
SELECT 'City break', 'Istanbul in a long weekend',
       'Fly in on Friday, sleep close to the water and be home on Monday. Compare stays by how far they are from the airport.',
       '/landing/istanbul.jpg', 'The Bosphorus and the old city of Istanbul at sunset',
       'Log in to book a stay', '/login', 2, TRUE
WHERE (SELECT COUNT(*) FROM landing_slides) = 1
  AND EXISTS (SELECT 1 FROM landing_slides WHERE image_url = '/landing/aurora-lofoten.jpg');

INSERT INTO landing_slides (badge, title, body, image_url, image_alt, cta_label, cta_link, display_order, active)
SELECT 'Ready-made trips', 'Lisbon, planned for you',
       'A flight, a hotel and the things worth doing, put together by us. Choose a departure and book it once.',
       '/landing/lisbon.jpg', 'The red roofs of Lisbon above the river Tagus',
       'Log in to book a package', '/login', 3, TRUE
WHERE (SELECT COUNT(*) FROM landing_slides) = 2
  AND EXISTS (SELECT 1 FROM landing_slides WHERE image_url = '/landing/istanbul.jpg');
