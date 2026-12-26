package app.cloy.devnote;

/**
 * Separate, non-repeating humor pools tailored for 18-year-old Indian college students.
 * Zero overlap across toys, zero counters, zero time-of-day greetings.
 */
final class DidYouKnowData {
    private DidYouKnowData() {}

    static final String[] STAR_NOTES = new String[]{
            "Shook loose some emergency sparkle.",
            "Plot twist: your friend forgot the charger again.",
            "Manifesting a working projector on the first try.",
            "Mentally already on the Goa trip nobody booked.",
            "Your bank balance just blinked twice.",
            "Stardust cost: ₹0. Mood boost: priceless."
    };

    static final String[] POND_NOTES = new String[]{
            "Smooth ripples — cleaner than a freshly wiped whiteboard.",
            "One slow tap, three worries muted.",
            "Quieter than the last bench when attendance is called.",
            "Floating gently like your willpower on a long lab day.",
            "No pop-ups, no notifications, just calm rings.",
            "Drag softly to draw your own little ocean.",
            "Even the corridor noise just faded a little.",
            "Notice how nobody is asking for your hotspot here?"
    };

    static final String[] FIRE_NOTES = new String[]{
            "They gathered closer like friends spotting free Wi-Fi.",
            "Notice how softly they glow without trying so hard.",
            "Swirling calmly — quieter than the hostel terrace.",
            "Hold still for two seconds and watch the little orbit.",
            "Gentle golden sparks, zero alarms, zero deadlines.",
            "Even the moon looks chill tonight.",
            "Tap Breeze — they always drift back home.",
            "Tiny lanterns for a tired brain."
    };

    static final String[] BUBBLE_NOTES = new String[]{
            "BOOM! Stress shattered.",
            "That pop hit SO cleanly.",
            "Out with the tension!",
            "One more burst, lighter head.",
            "Nothing beats a crisp shockwave pop.",
            "Keep bursting till your shoulders drop!",
            "Pop! Cleaner than a cancelled quiz.",
            "Phone at 1% during UPI payment hits different.",
            "That pen you lent in week one is legally gone now.",
            "Popped faster than your data pack on reels.",
            "Mom’s ‘call me, urgent’ was about drinking water.",
            "Stress quietly left the chat."
    };

    static final String[] TTT_WIN_NOTES = new String[]{
            "Winner gets the seat right under the fan.",
            "Victory tastes better than a hot canteen samosa.",
            "Clean sweep! Now lend your friend ₹20.",
            "Played smoother than skipping an awkward phone call.",
            "Trophy unlocked: bragging rights until the bell rings."
    };

    static final String[] TTT_BOT_WIN_NOTES = new String[]{
            "Bot won — blame lag even though this is offline.",
            "Friendly Bot says ‘gg bro’, rematch?",
            "Not even 5G could’ve saved that diagonal.",
            "Bot got lucky like guessing the right MCQ option."
    };

    static final String[] TTT_DRAW_NOTES = new String[]{
            "Truce signed faster than a friend’s proxy promise.",
            "Deadlock — just like the WhatsApp trip-planning group.",
            "Both geniuses, zero winners. Shake hands!"
    };

    static final String[] SNAKE_WALL_NOTES = new String[]{
            "Smooth U-turn like a scooty dodging a pothole.",
            "Wrong turn? Nah, that’s called a scenic shortcut.",
            "Wrapped around cleanly — zero traffic police spotted.",
            "Reversing politely because the corridor was crowded.",
            "Took a detour straight past the attendance register."
    };

    static final String[] SNAKE_FOOD_NOTES = new String[]{
            "Snagged a snack faster than free pizza disappears.",
            "Maggi-powered speed boost (still zero rush).",
            "One more dot collected — mom would be mildly proud.",
            "Chomp! Better than finding extra fries at the bottom.",
            "Cruising calmly — Spotify ad hasn’t interrupted yet."
    };

    // Exactly 100 unique {emoji, text, tag} cards
    static final String[][] DYK_ITEMS = new String[][]{
            {"📸", "93% of whiteboard photos taken during lectures live peacefully in your gallery until storage hits 99% next year.", "Sacred gallery archive"},
            {"🧮", "Typing 25 + 15 into the phone calculator during a test isn’t weak math — it’s called verifying with a second opinion.", "Trust nobody"},
            {"🧹", "A hostel desk stays messy for three months, then gets spotless the exact night before a huge exam.", "Productive delay"},
            {"👀", "Looking straight down at a blank page while nodding seriously cuts your chances of being asked a question in half.", "Front-row shield"},
            {"📘", "Copying a lab record inside a completely different subject’s lecture is basically earning a bonus multitasking degree.", "Quiet hustle"},
            {"💬", "Replying ‘noted’ in the class WhatsApp group from under a blanket counts as executive-level communication.", "Peak professionalism"},
            {"🧪", "Someone in every batch owns zero lab coats yet miraculously finds a fresh one outside the lab door every single week.", "Hallway magic"},
            {"⏰", "Checking the wall clock seven times in twelve minutes scientifically slows down the last lecture by 40 percent.", "Time glitch"},
            {"🗂️", "Naming a file ‘final_final_REAL_v3_submit.pdf’ is a rite of passage every college student earns with honor.", "Real IT skills"},
            {"🪟", "The quiet race to claim the seat right under the fan reveals stronger strategy than most board games.", "Seat diplomacy"},
            {"😴", "Resting your chin on your palm can make a tiny power nap look like deep philosophical concentration.", "Award-worthy acting"},
            {"🖥️", "Opening 18 PDF tabs at once instantly boosts confidence, even before you actually read page one.", "Academic vibes"},
            {"📎", "Every group project has one slide designer, one 11:58 PM font fixer, and three people asking ‘which part is mine?’.", "Balanced squad"},
            {"🔊", "Lowering your media volume to zero before silencing your phone — because even the vibrate feels loud in a quiet room.", "Stealth pro"},
            {"🎧", "Wearing earbuds with no music playing is the politest invisible force field ever invented for crowded corridors.", "Peaceful commute"},
            {"🖊️", "A smooth-flowing blue pen that never skips gets protected harder than a birthday cake slice in a hostel.", "Legendary item"},
            {"🎒", "Inside almost every backpack: a tangled charger, one mysterious receipt, an old syllabus printout, and pure hope.", "Starter kit"},
            {"🤝", "Locking eyes with your friend who is also confused brings instant inner peace faster than reading Chapter 1 twice.", "Shared wisdom"},
            {"📱", "Opening reels for a quick 5-minute break somehow bends space-time into an hour before you notice.", "Time travel"},
            {"🍽️", "Hearing ‘good food in the mess today’ triggers faster cardio than any campus sports day sprint.", "Sprint unlocked"},
            {"🤫", "A soft ‘psst’ during roll call activates instant superhero teamwork across three benches at once.", "Squad goals"},
            {"🔋", "Sitting calmly near a wall socket at 4% battery builds genuine patience and character.", "Socket survival"},
            {"📅", "Saying ‘I’ll start properly from Monday’ keeps hope beautifully alive every single week of the semester.", "Fresh reset"},
            {"🪪", "Walking briskly with a folded notebook makes you look 10 times busier, even while heading to buy a puff.", "Master of pace"},
            {"🧦", "One sock from every laundry cycle quietly leaves to start a brand-new life somewhere beyond campus.", "Unsolved case"},
            {"🎶", "The exact song you skipped ten times suddenly becomes a masterpiece when you should be revising formulas.", "Brain DJ"},
            {"🍕", "Splitting a ₹200 snack four ways requires more honest accounting than a multinational bank audit.", "Honest math"},
            {"🪞", "Checking your hair in the tinted glass of a parked scooter counts as a completely valid mirror.", "Street style"},
            {"🍜", "Midnight noodles taste statistically 300 percent better when eaten straight from the bowl with two borrowed spoons.", "Hostel Michelin"},
            {"🚀", "Half the friend group is already planning a massive beach trip, even though nobody owns a confirmed ticket yet.", "Annual dream"},
            {"⚡", "Your charger cable works only at one exact 37-degree angle, and bumping the table cancels the treaty.", "Fragile alliance"},
            {"🛋️", "Changing from outside clothes into loose hostel track pants immediately lowers global stress levels.", "Instant upgrade"},
            {"📞", "Seeing ‘Mom calling’ makes you check your posture, clear your throat, and sound unusually healthy.", "Actor unlocked"},
            {"🥤", "Offering one friend a sip of your cold drink always comes with the silent prayer: ‘please leave half.’", "True bravery"},
            {"🧠", "Your brain forgets an easy formula during a quiz, then happily remembers a commercial jingle from 2014.", "Selective RAM"},
            {"🏃", "Running for the bus with a heavy bag is basically free leg day nobody signed up for.", "Fitness hack"},
            {"🌧️", "The second you decide to leave your umbrella in the room, the sky remembers it has unfinished business.", "Weather prank"},
            {"💡", "Your best startup ideas, life speeches, and comebacks arrive quietly while staring at the shower wall.", "Shower genius"},
            {"✍️", "Writing your name super neatly on the first page of a new notebook lasts exactly until page four.", "Short-lived art"},
            {"🎯", "Tossing a crumpled paper ball into the dustbin from across the room feels like winning an international trophy.", "Clean swish"},
            {"📚", "Highlighting an entire textbook page in bright yellow simply creates a glowing yellow textbook.", "Neon aesthetics"},
            {"🤣", "Laughing silently during a dead-serious silence is ten times harder than lifting dumbbells.", "Core workout"},
            {"🧊", "Putting an empty water bottle back into the fridge is a crime that tests even the strongest hostel friendships.", "Roommate rule"},
            {"📶", "Holding your phone awkwardly near the window for one extra bar of signal is our generation’s yoga pose.", "Signal warrior"},
            {"🎁", "Finding an old ₹50 note inside a jeans pocket feels wealthier than receiving a bonus check.", "Hidden treasure"},
            {"🚶", "That funny awkward moment when you wave back at someone who was actually waving behind you.", "Play it cool"},
            {"🛒", "Filling an online shopping cart with ₹4,000 of cool stuff, smiling, and closing the app saves money brilliantly.", "Window clicking"},
            {"🔑", "Tapping all three pockets and shouting ‘found it!’ while the phone is literally in your hand happens weekly.", "Short circuit"},
            {"🎵", "Humming one random line of a song you don’t know the rest of creates an entire remix in your head.", "Solo concert"},
            {"😎", "Putting a reminder titled ‘do that thing’ feels helpful until future-you has zero clue what ‘that thing’ meant.", "Mystery quest"},
            {"🍪", "Opening a biscuit pack silently inside a quiet room requires surgical hands and unbelievable focus.", "Stealth snack"},
            {"🚦", "Checking left, right, and left again on a one-way street is the official badge of Indian wisdom.", "Smart habit"},
            {"🧃", "A tiny drop of cold water splashing your face resets your energy faster than ten motivational quotes.", "Simple refresh"},
            {"🪑", "Spinning slowly on an office stool for four seconds solves zero problems yet feels undeniably good.", "Little joys"},
            {"📝", "Turning off the alarm ‘for just five more minutes’ is the most confident gamble students take daily.", "High stakes"},
            {"🎬", "Spending 35 minutes choosing a movie to watch, then falling asleep before the opening credits finish.", "Classic cinema"},
            {"🫶", "Checking if your friend reached home safely makes you silently the MVP of the whole group.", "Quiet kindness"},
            {"🌟", "Every single person you think has life figured out is also Googling basic stuff privately at midnight.", "We’re all learning"},
            {"😂", "Saying ‘I’m fine’ while smiling after losing rock-paper-scissors for the garbage duty takes real maturity.", "Fair game"},
            {"🚪", "Pushing a door clearly marked ‘PULL’ — then looking around hoping nobody witnessed it.", "Happens to legends"},
            {"🧩", "A calm five-minute break actually helps your brain connect dots faster than staring hard at the same page.", "Real science"},
            {"📎", "Saving 47 memes to ‘send later’ and then sending all 47 in one chaotic burst feels glorious.", "Friendship fuel"},
            {"🛏️", "Flipping your pillow over to the cool side ranks easily inside the top five simple human pleasures.", "Pure comfort"},
            {"🍿", "Eating half your movie snacks during the trailers is practically mandatory tradition.", "Early victory"},
            {"😄", "A random compliment from a stranger or classmate somehow stays in your memory for the whole month.", "Free magic"},
            {"📖", "Turning down the car radio just to read a street signboard better actually helps the brain focus.", "Focus hack"},
            {"💬", "Typing a long thoughtful reply, deleting it, and sending a solid thumbs-up is minimalist poetry.", "Short & sweet"},
            {"🎤", "Singing in full confidence when nobody is around adds at least 20 percent extra emotional range.", "Grammy moment"},
            {"👟", "Finally peeling the tiny protective plastic film off a brand-new gadget feels like a mini festival.", "Crisp joy"},
            {"🎈", "Every mistake you cringe about right now will turn into your funniest story in just two years.", "Future laugh"},
            {"🌈", "The smell of fresh rain hitting warm ground instantly slows down the loudest racing thoughts.", "Earth therapy"},
            {"🧑‍🤝‍🧑", "Finding that one friend who matches your exact nonsense energy makes college ten times lighter.", "Rare gem"},
            {"📷", "Taking 19 group selfies just to pick the very first one you took is undefeated law.", "Every single time"},
            {"🏆", "Drinking a full glass of water right now genuinely upgrades your mood within minutes — no app required.", "Tiny win"},
            {"🎨", "Doodling random stars in the corner of your notebook actually keeps listening focus sharp.", "Smart doodle"},
            {"😄", "You survived every single awkward presentation and tough week before this one — your track record is 100%.", "Quiet strength"},
            {"🛍️", "Buying a shiny new notebook automatically unlocks a temporary feeling that your whole life is organized.", "Fresh page magic"},
            {"🎧", "Finding a song that matches your exact mood on the first shuffle feels like the universe winking.", "Good frequency"},
            {"🍪", "Sharing the last snack bite without keeping score quietly builds the best kind of memories.", "Real warmth"},
            {"😂", "Saying ‘tell me honestly’ to your friend while secretly hoping they just say ‘you did great’.", "Very human"},
            {"🚴", "Catching every single green traffic light in a row makes you feel secretly chosen by fate.", "Lucky streak"},
            {"📐", "Drawing a surprisingly perfect circle freehand without a compass deserves a quiet round of applause.", "Pure skill"},
            {"✨", "Small wins count massively — sending one overdue email or finishing one page still moves life forward.", "Keep going"},
            {"🧃", "Putting your phone face down for ten quiet minutes feels weirdly refreshing, like stepping outside.", "Mini reset"},
            {"🐾", "Seeing a friendly campus dog nap peacefully in the shade automatically repairs bad moods.", "Campus therapist"},
            {"📣", "Cheering loudly when the Wi-Fi finally reconnects after two dead minutes brings strangers together.", "Unity moment"},
            {"🎵", "Hearing the teacher announce ‘let’s wrap up five minutes early’ creates instant silent confetti.", "Best sentence"},
            {"🌱", "Growth is quiet — you are way kinder, smarter, and braver than you were twelve months ago.", "Fact check"},
            {"😜", "Checking the fridge twice at lower standards hoping new snacks magically appeared the second time.", "Optimism level 100"},
            {"🧦", "Matching slippers by mistake while rushing out is basically accidental avant-garde fashion.", "Trendsetter"},
            {"💛", "You do not have to solve your entire future today — handling just the next small step is plenty.", "Gentle truth"},
            {"🤝", "Offering a spare pen to someone scrambling before a test earns instant lifetime goodwill.", "Good karma"},
            {"🌬️", "Three slow exhales genuinely tell your body it can drop its shoulders and unclench its jaw.", "Try it now"},
            {"😄", "One goofy meme sent to the right person can rescue an entire heavy day in two seconds flat.", "Tiny superpower"},
            {"🪴", "Notice how nobody else remembers that tiny trip on the stairs five minutes after it happens.", "Breathe easy"},
            {"📸", "The blurry candid photos always end up being treasured way more than the posed ones.", "Real memories"},
            {"⭐", "Taking a pause to laugh is not wasting time — it’s literally recharging the battery that gets you through.", "Worth every second"},
            {"😂", "Pretending you didn’t hear a bad joke just to watch your friend repeat it louder is mischievous gold.", "Harmless fun"},
            {"💫", "Somewhere out there, someone is genuinely grateful they got to share a laugh with you.", "Keep smiling"},
            {"🎉", "You’re doing way better than your overthinking brain gives you credit for — give yourself a break.", "Reminder from CLOY"}
    };
}
