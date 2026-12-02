# Millionaire app: project notes

Read this first, then check the code. These notes may be out of date.
Last updated: 1 December 2026.

## Owner
- Owner UID (Firebase Authentication): `AT0ZQHRqVIaSMHP2a8PYfU8MT7A2`
- The Owner role is active: UID in `firestore.rules` (server) and `AppConstants.OWNER_UID` (UI).
- Never put passwords, owner email or phone numbers in the code.

## Working style
- Reply in short, simple Roman Urdu. The user works only from a phone (Infinix Hot 40i, Android 13).
- Write code on a branch, check it with the GitHub build, merge into `main` only with permission.

## App
- WhatsApp-like community chat: groups, coins, 16 authority levels. Display name: Millionaire (was Raabta).
- Made with Gemini AI Studio. Kotlin, Jetpack Compose, Room, Firebase.
- Package: `com.rabbta.chatapp.v1`. Firebase project: `rabbta-16040` (Spark plan). Target: about 5000 users.
- Newest work is on branch `cannon-game` (built on `spin-wheel-owner-wallet`: Lottery and animated gifts). Neither is in `main` until the user allows it.

## Build and install
- GitHub Actions > Build APK > Run workflow > branch `cannon-game` > artifact `app-debug`.
- Install with a Split APK Installer (the file manager showed "App wasn't installed", cause unknown).

## Done
- Startup crash fixed (Room KSP compiler enabled).
- Fixed debug signing with the repo keystore.
- Firebase: Email/Password enabled, Firestore created, `firestore.rules` published in the console.
- Phase 1: online sign up, login, password reset by email, password change, user search by email or name.
- Hardcoded owner account, demo accounts and on-screen temporary password removed.
- Display name changed to Millionaire. GitHub build passed.
- Owner has an account in Firebase Authentication (UID above).

- Phase 2 code: online friend requests and 1-to-1 chat (messages are deleted from the server after
  delivery and kept in Room on the phone). Needs the new `firestore.rules` published and a two-phone test.
- Search tested successfully on the owner's setup.

- Phase 2 tested on two phones: search by email, friend request and messages arrive.
- Black and gold theme (#080808, #D4AF37, #FFD76A, #FFFFFF), always dark. Sent bubble text fixed.
- Public profile (name, coins if allowed, authority) synced; name search uses keywords.
  These values come from the user's phone and are NOT trusted until phases 4 and 5.
  Profile pictures and mobile numbers are not synced.

- Owner Admin Panel (users, online/offline, registration date, accounts per device, own coins and
  authority), FAQ page, link blocking and flood control (warning, then 90 s). Needs rules republish and testing.
  Flood control is enforced on the phone only.

## Requested later (28 Nov), not built yet
- Profile: name, country with small flag, mobile (can hide), email (can hide), authority, level, registration date.
- Unique User ID chosen by the user: shown to everyone, searchable, login with User ID + password.
- People section: all users with names, open profile and chat, filter and count by country.
- A searched user's profile shows at the top which group they are online in.
- Staff appointed only by the Owner: Mentor (answers app questions), Cop (reports illegal activity with the
  user ID to the Owner's Reports section), Moderator (2 h group kick; repeat: 2 h ban from all group chat).
- Support section: duties in English, contact available staff, apply for a staff role.
- Owner adds top-up payment methods from the Admin Panel (note Google Play billing policy for the store).

## Pending
- Test phase 2 on two phones, then merge into `main` (ask first).
- No push notifications yet: messages arrive while the app is running or when it is next opened.
- Groups, coins and ratings are still local to each phone.
- Recommended: make the repo private and change any previously used passwords.
- KSP 2.3.5 shows a red annotation in the build, which still passes (optional upgrade: 2.3.12).

## Requested features
- A. Owner Admin Panel (in menu, Owner only): raise or lower own authority freely, take any number of coins,
  list all registered users, show online and offline counts, show how many IDs were used per device/IP.
- B. ID switching: stay logged in to any number of IDs.
- C. FAQ page with basic questions and answers about the app.
- D. Group list with public and private groups: Owner's group on top, then ordered by member count.
- E. Member list inside a group; tapping a name opens the profile.
- F. Spin game: 1 coin, 3 coins, 1 outline star, 3 outline stars, "try again after 24 hours".
  Random reward, one spin per user every 24 hours.
- G. Owner sends a message to all users as a WhatsApp-style heads-up notification.
- H. Rating page: top 10 coin buyers, top 10 authority users, top 10 popular groups.

## Phases
2. Friend requests, 1-to-1 chat (code written, testing pending)
3. Online groups (D, E)
4. Owner role and Admin Panel (A)
5. Coins, spin (F), rating (H)
6. Notifications (G), ID switching (B), FAQ (C)

## Open questions
1. Use a device ID instead of IP address? (mobile networks share IPs)
2. Free plan only, or Blaze when needed?
3. Equal spin chances, or rarer big rewards?

## Technical notes
- Owner rights, coins and authority must be enforced server side.
- A tamper-proof random spin and in-app broadcast notifications need Blaze/Cloud Functions.
  On the free plan, notifications can be sent from the Firebase console.
- Free Firestore quota: 20,000 writes and 50,000 reads per day. Keep usage low.

## Play Store (later)
Target SDK 36, release-signed AAB, developer account, 12 testers for 14 days, privacy policy,
account deletion, report/block, and Google Play Billing for selling coins.

## Group stage, shop and avatars (branch spin-wheel-owner-wallet)

- Rocket button in the group header opens the Group Switcher (Own, Popular, Last visited, Favourite, search).
- Favourites: groups/{id}/favorites/{uid} + users/{uid}/favoriteGroups; counter groups/{id}.favoriteCount changes in one transaction.
- Group Info screen (tap the group name): stats, favourite, weather (free: simple/snow/rain), edit info, Buy Background, My Backgrounds.
- Shop (Menu > Shop): free weather + paid backgrounds. Catalogue in backgrounds/{id} (small preview) and backgroundImages/{id} (picture, 720x480 WebP, made on the Owner's phone by BackgroundImageProcessor).
- Purchase = one batch: coins taken, groups/{id}/purchases/{pid}, bgSales/{pid}; then the group is updated with bgId/bgPid/bgUntil. Expiry is bgUntil; after it the free blank stage shows again (no job needed).
- Stage sits below the messages (720x312, hidden while the keyboard is open). Who is in the room lives in the Realtime Database (stage/{groupId}/{uid}: n, x, s; rules in database.rules.json). onDisconnect removes a person about a minute after the connection is lost.
- Avatars: avatars/{uid}.n is the free choice, once for life. Other avatars cost coins for some days (built-in: 1 coin, 15 days; Owner uploads in avatarShop/avatarImages, sales in avatarSales). Expiry falls back to the free one.
- Every purchase writes wallets/{uid}.lastPurchase so one payment cannot cover two purchases.
- Profile has bio (no links) and gender. Sign-up suggests a free User ID from the email or name.
- Owner panel: tabs "Groups", "Backgrounds" and "Avatars".
- Not built: server-side expiry notifications and Cloud Functions (free plan), per-group online counts in the switcher list, Group Activity and Group Statistics screens.
- The latest code is on branch spin-wheel-owner-wallet (newer than firebase-phase-1). Publish its firestore.rules.
- Security rules have not been tested with an emulator or reviewed independently.
- Tapping an avatar opens actions: greetings (message with toId, highlighted for that user), supervisor, kick, blacklist, whitelist, profile, others at the same spot, and Move (swipe on the stage, then Done; overlap allowed). x = -1 means "just arrived": newest first from the left. Arrivals teleport in; departures teleport out with "X left the group" over the chat. Crown = group owner, star = supervisor.
- Group Settings (from Group Info): supervisors with permissions kick/black/white; blacklist 15 days; whitelist permanent, third supervisor kick blacklists. A kicked user who is not whitelisted waits 1 hour (our choice; REJOIN_WAIT_MS).
- Menu > Shop has two tabs: Costume (avatars) and Gifts. Group backgrounds are bought from Group Info; weather is only in Group Info.
- Room presence: com.example.room.StageRoom (one room at a time, outside the screens) plus RoomService (foreground service, quiet notification, partial wake lock). Leaving: exit button, other group, "Group chhorein", logout or account switch, app swiped away, removed or kicked.
- Gifts: gifts/{itemId} (shop, small WebP inside, Owner panel tab "Gifts"), ownedGifts/{id} (holder; giving to an accepted friend changes only the holder), giftSales/{id}. The profile Info page shows the newest six; tapping the section shows all.
- Wallet.lastPurchase names the kind and id ("avatar/..", "bg/group/..", "gift/..", "cannon/.."), so one payment cannot buy two things.
- Chats follow new messages (ChatFollow.kt); a reader of older messages is not moved.
- Setup needed once: create the Realtime Database in us-central1, publish database.rules.json there, and publish firestore.rules. Spark plan limit: 100 simultaneous Realtime Database connections.
- Realtime Database rules cannot check group membership; the app shows only members. The branch claude-stage-costumes-gifts is an unmerged parallel attempt; its ideas were reworked here.
- Group chat shows only messages sent since the user entered the room (StageRoom.chatSince); leaving gives a fresh chat next time. Staff visitors who are not members see all. "X appeared in the group" / "X left the group" notes are made on each phone from the stage list (not stored). This is an app behaviour: the rules still let members read older messages.
- Crazy Knife has 20 levels (LEVELS table in knife_hit.html, boss every 5th). One token (0.50 coin, or the spin's token slice) is one game from level 1. "Collect" pays the amount of the last passed level (domain/KnifeRules.kt, same table in firestore.rules knifePayout) and ends the game; a knife hit loses it. State is in knife/{uid} {tokens, level, active, at}; code in CloudKnifeService.kt, KnifeGameScreen.kt, KnifeLobby.kt. The page talks to the app through the KnifeApp JavaScript interface.
- Limit to know: with no Cloud Functions the rules cannot see the game being played. A modified app could report levels (one per second at most) and collect up to 27 coins per token.
- wallets/{uid}.cents (0-99) holds hundredths of a coin; only the knife game changes it. Show balances with coinText().
- Spin wheel is drawn in ui/screens/SpinWheel.kt; slice order in SpinRewards.WHEEL and firestore.rules spinReward/knifeTokenSpun must match.
- The bottom bar is ui/HomeBar.kt; the Owner panel opens on blocks (panelSections in OwnerPanelScreen.kt). Shared look: ShopBlocks.kt and GlowViews.kt.
- Menu > Games shows one block per game (Spin Game, Crazy Knife); add new ones in GamesScreen.
- Group Info > Group Fund: groups/{id}.fund and fundPublic, donations in groups/{id}/donations. Only the group owner spends it, on backgrounds (purchase with fromFund).
- Suggestions: sent from Support, stored in suggestions/{id}; the Owner reads them in the Chat tab > Suggestions Box.
- Auras: res/drawable-nodpi/aura_01..16.webp (Owner's art, centre softened; 16 is the black one), styles in domain/AuraStyles.kt. Shown behind avatars on the group stage only (ui/components/AvatarAura.kt), level from users/{uid}.authorityCoins. Level 1 now starts at 5 authority. The round profile pictures keep the Owner's pulsing ring (none at level 0).
- Shop front page has four blocks, two in a row (ShopBlocks.kt): Costume, Gifts, Teleportation, Crown.
- Teleports: 20 fixed styles in domain/Teleports.kt (prices 1/2/3/5, 15 days; same numbers in firestore.rules teleportOffer), drawn by ui/components/TeleportEffect.kt. Bought ones in avatars/{uid}/teleports, sale records teleportSales, chosen one in avatars/{uid} tp/tpPid/tpUntil (needs the free avatar first). wallet lastPurchase "teleport/{id}".
- Stage pictures are now 720x400 (STAGE_RATIO). The activity uses adjustResize and RaabtaApp applies imePadding once; do not add window panning.
- Authority guide shows each level's animated aura.
- Crowns: 40 fixed vector crowns in domain/Crowns.kt (8 shapes x 5 colours), drawn by ui/components/CrownArt.kt. 1 coin, lifetime. Owned avatars/{uid}/crowns/{crownId}, sales crownSales/{uid}_{crownId}, worn one avatars/{uid}.crown, wallet lastPurchase "crown/{id}". Shown on the head on the group stage (and in the Shop preview) only. Head positions of the built-in avatars are measured values in ui/screens/CrownViews.kt.
- Authority benefit texts: domain/AuthorityBenefits.kt (built from AuthorityEngine numbers); shown in the Menu guide and from the authority section of the profile Info page.
- Authority powers (CloudPowerService.kt, PowerViews.kt; limits enforced in firestore.rules, same numbers as AuthorityEngine): Level 2 needed to become supervisor; Level 3+ authority kick (groups/{id}/akicks, waiting time in powers/{uid}); kicked user gets a popup and files complaints/{groupId_uid_millis}; the group owner reads them in Chats > "(System)" with the last 10 messages read from the group chat, then ignores or judges unfair (groups/{id}/unfair counts; Level 12-16 protected 1-5 times; otherwise 24 h kick); Level 14+ enters private groups and mutes the group owner (groups/{id}/chatbans); supervisors cannot blacklist Level 15+; a blacklisted Level 16 may buy a 1 hour pass (groups/{id}/passes, 50 coins, no powers there).
- Choices made where the Owner's text did not say: supervisors, the group owner and the app Owner cannot be authority-kicked; whitelisted users may return after an authority kick (not after a punishment); users below Level 1 can still chat; the group owner's ordinary kick/blacklist buttons are unchanged.
- The whole app UI is in English (Nov 2026). Write new user-facing text in English. (The Owner still chats in Roman Urdu.)
- The Menu, Games and Shop pages share the block design in ui/screens/ShopBlocks.kt (add a ShopBlock to add an entry). The Owner Panel block shows for the Owner only.
- Crazy Knife (assets/games/knife_hit.html in a WebView): the WebView needs MATCH_PARENT layoutParams, otherwise the page has no height and only the blue background shows.
- After a push, start the "Build APK" workflow: it does not run by itself.
- Design rule: every page uses the block look from ui/screens/GlowViews.kt (glow(), BlockBadge, BlockTabs, SectionCard, PersonRow) and ShopBlocks.kt for menus. Use these for new pages; do not add plain Material cards or tab rows.
- Profile Info (ProfileDialog.kt) is a full screen page: avatar banner with counts, coins, authority gems and stars (drawn in ui/components/AuthorityGems.kt), rank by authority (count query), details, gifts (GiftViews.kt ProfileGifts/AllGifts), then role tools. It opens other pages through LocalOpenRoute and shows app messages itself, because it covers the app message bar.
- Lottery (Menu > Games): ticket 0.60 coin, 10 lines with Left/Right, prizes 1 to 500 (domain/LotteryRules.kt, same numbers in firestore.rules). Code: CloudLotteryService.kt, LotteryScreen.kt, LotteryIcon.kt. lottery/{uid} holds the newest ticket, lotteryWins/{uid_ticket} the last winners.
- The winning side of a line comes from the MD5 of uid, ticket, line and the server time of the choice, computed the same way in the app and in the rules. It is a true 50/50; the best average return is 0.50 coin per ticket. Do not move the decision to the phone, and do not judge a choice in the write that saves it.
- Game payments change wallets/{uid}.cents; paidFor and paidForGroup require cents unchanged, so one wallet write cannot pay for a game and a shop item.
- Animated gifts: 24 original pictures drawn by tools/gift_art.py (res/drawable-nodpi/gift_*.png), listed in domain/LiveGifts.kt. The Owner adds them to the shop from Owner panel > Gifts ("Animated Gifts"); their records have no picture. GiftPicture (GiftPictureView.kt) shows every gift with a glow and animates these. Do not add artwork copied from other apps.
- Cannon game (Menu > Games): page assets/games/cannon.html in a WebView; the app side is ui/screens/CannonGameScreen.kt, data/remote/CloudCannonService.kt (balls, barrels), data/remote/CloudCannonRoomService.kt (the arena) and domain/CannonRules.kt. All players share one set of barrels and one arena.
  - Owner panel > Cannon saves cannonConfig/main: price of Gold, Fire, Explosive ball and Green Light (coins), and up to 10 rewards each for wooden, Armored and Gold Armored barrels (gift, game item, authority star, coins). The Silver Star (75 authority) is a fixed barrel.
  - cannon/{uid}: ball stock and the running shot. cannonBoard/main: the nine numbered barrels, the armored one, its cracks and the layout, the same for every player. A barrel's content follows from the board's start time and the barrel number (cannonMix, same formula in CannonRules and firestore.rules). A claim is one transaction on both documents, so when several players hit one barrel only the first wins; the others get "Another player won this barrel first." The rules tie a board change to the player's own record in the same write (cannonBoardWon / cannonBoardCracked and cannonBroken / cannonCracked).
  - Arena (Realtime Database, database.rules.json node cannon/{uid}): name, avatar look, place, aim, loaded ball, shot counter and the latest result text. Removed by onDisconnect. Players without a ball stand outside the flags; everybody waits 30 s (red light) after coming in.
  - Limit to know: the rules cannot see where a ball was aimed. A modified app could pick which barrels a shot wins (at most 4, or 9 and the Silver Star for Explosive, and the Silver Star once per shot). It cannot get free balls or rewards that are not in the barrels.
  - Won gifts are ownedGifts records with price 0. Leaving the screen in the middle of a shot loses the barrels that were not saved yet.
  - The rules were not run on a server or emulator. Page logic was tested in a browser with a stand-in for the app.
