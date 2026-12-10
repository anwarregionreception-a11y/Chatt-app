# GalaxyOra start screen pictures

Put each picture in `app/src/main/res/drawable-nodpi/` as `splash_v1.jpg` ... `splash_v10.jpg`
(JPG or PNG, 941 x 1672 or the same shape). Every time the app opens, one of the pictures that
exist is chosen at random. `splash_v1.jpg` is the girl. All pictures must keep the same layout
as `splash_v1.jpg` (G logo and crown, planets, castle with waterfall, robot, five promises);
only the person on the rock changes. The animations (crown glow, GalaxyOra shine, planet, waterfall,
castle lights, robot blink) are drawn over every picture; the hair-in-the-wind effect is only for
pictures listed in `windyHair` in `GalaxySplash.kt`.
