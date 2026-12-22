# Wuthering Waves theme pack

Six characters for RinggitWise: Jinhsi, Changli, Camellya, Shorekeeper, Carlotta and Yinlin. Each one has their own colours and a drawn design, and each spending card on Home shows a different character. The main character, picked in Settings, also sets the colours of the whole app.

The pack is built into the app. Turn it on in **More > Settings > Theme pack**.

## Adding character pictures

The app doesn't come with pictures of the characters, because the art belongs to Kuro Games. You can add your own pictures, for example wallpapers or screenshots you saved.

1. Copy this folder to your phone, or make a new folder.
2. Put a picture of each character in it, named after them: `jinhsi.png`, `changli.jpg`, `camellya.webp`, `shorekeeper.png`, `carlotta.png`, `yinlin.png`. Capital letters don't matter. Any you skip keep their drawn design.
3. In **Settings > Theme pack**, tap **Add pictures from a folder** and choose the folder.

The pictures are copied into the app and never leave your phone. Tall pictures with the character near the top work best, as the card shows the top part on its right side.

## Making your own pack

Edit `pack.json` to change names, colours or the drawn design, or to add characters (up to 12). Each character can have:

| Field | What it does |
| --- | --- |
| `id` | Short name, letters and digits only. Pictures named after it are matched to the character. |
| `name` | Shown on the card. |
| `subtitle` | Small text beside the name. |
| `image` | A picture file name to use instead of matching by `id`. |
| `motif` | Drawn design without a picture: `halo`, `embers`, `camellia`, `butterflies`, `crystals` or `lightning`. |
| `deep`, `deeper` | The card's colours, as `#RRGGBB`. Keep them dark so the white text stays readable. |
| `accent` | The name, the drawn design and the app's accent in dark mode. Keep it light. |

Put `pack.json` in the folder with the pictures and choose the folder in Settings.
