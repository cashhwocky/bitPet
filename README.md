# bitPet

A virtual pet for **bitDroid** that you actually have to take care of.

Your pet lives in real time. **Easy mode** (default) is relaxed: slow needs, rare sickness, and your pet never leaves. Turn on **Hard realistic care** and it gets hungry, thirsty, bored, tired and dirty even when the app is closed. It poops, it gets sick, it needs sleep at night, and if you neglect it long enough it **runs away**.

The home-screen widget shows how your pet is feeling and what it needs right now.

## Pets
Cat (Orange, Black, Gray, White, Calico) · Vee Cat (bitDroid's mascot) · Fox · Bunny · Puppy · Axolotl · Ghost · Dragon · Slime

Each species has its own traits: bunnies poop more, axolotls get thirsty fast, foxes need a lot of play, dragons are always hungry but tough, cats hate baths.

## Care
Feed · Water · Treat · Play · Cuddle · Clean up · Bath · Lights · Medicine

- Overfeeding or too many treats can make your pet sick.
- Poop left lying around makes them dirty and sick.
- Leave the lights on at night and they get cranky and tired.
- Medicine only helps when they're actually sick.

## Build
`gradle :app:assembleRelease` (Gradle 8.14, JDK 17). Every push to `main` builds an APK; a GitHub release is created when `versionName` changes.

Made by Alex Desrosier
