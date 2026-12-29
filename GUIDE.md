# Publier Échéo : guide pas à pas

**Ce dépôt est public : le code, l'historique, votre pseudo GitHub et les journaux de publication sont visibles par tous.** Si votre pseudo permet de vous identifier, changez-le avant de commencer.

Ne collez jamais un jeton ou un mot de passe dans une conversation.

## 1. Adresse « noreply »

GitHub > **Settings > Emails** : cochez **Keep my email addresses private** et **Block command line pushes that expose my email**. Notez l'adresse `…@users.noreply.github.com`.

## 2. Le dépôt

Sur <https://github.com/new> : `echeo`, **Public**, sans aucun fichier.

Si vous aviez créé `echeo-source` ou un jeton `publication-echeo`, ils ne servent plus : supprimez-les.

## 3. La clé de signature

Dans PowerShell. La commande demande un mot de passe (au moins 6 caractères) : choisissez-le long et rangez-le dans un gestionnaire de mots de passe.

```powershell
New-Item -ItemType Directory -Force "$HOME\echeo-cle"
```

```powershell
& D:\Dev\jdk17\bin\keytool.exe -genkeypair -keystore "$HOME\echeo-cle\echeo.p12" -storetype PKCS12 -alias echeo -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Echeo"
```

**Sauvegardez la clé hors de GitHub** : copiez `echeo.p12` sur deux supports distincts (clé USB, gestionnaire de mots de passe). Sans ce fichier et son mot de passe, plus aucune mise à jour ne pourra s'installer par-dessus l'application.

## 4. Les secrets

Dépôt `echeo` > **Settings > Secrets and variables > Actions > New repository secret** :

| Nom | Valeur |
|---|---|
| `KEYSTORE_PASSWORD` | le mot de passe de la clé |
| `KEYSTORE_BASE64` | le résultat de la commande ci-dessous |
| `PRIVATE_TERMS` | nom, prénom, e-mail, banque, un par ligne (jamais votre pseudo) |

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\echeo-cle\echeo.p12")) | Set-Clipboard
```

Après l'avoir collé, videz le presse-papiers :

```powershell
Set-Clipboard -Value " "
```

## 5. Les mêmes termes sur votre PC

Ils servent au contrôle avant chaque envoi. Le fichier reste hors du projet. Saisissez un terme par ligne, puis enregistrez.

```powershell
notepad "$HOME\echeo-cle\termes-prives.txt"
```

## 6. Premier envoi

Remplacez `PSEUDO` et `ID+PSEUDO` par vos valeurs.

```powershell
Set-Location D:\Téléchargements\echeo
```

```powershell
git init -b main
```

```powershell
git config user.name "PSEUDO"
```

```powershell
git config user.email "ID+PSEUDO@users.noreply.github.com"
```

```powershell
git config core.hooksPath .githooks
```

```powershell
git remote add origin https://github.com/PSEUDO/echeo.git
```

Seulement si le dépôt `echeo` contient déjà un fichier (un README créé sur le site) :

```powershell
git fetch origin
```

```powershell
git reset origin/main
```

Puis, dans tous les cas :

```powershell
git add .
```

```powershell
git update-index --chmod=+x gradlew .githooks/pre-push
```

```powershell
git commit -m "Version 1.0.0"
```

```powershell
git push -u origin main
```

L'envoi est bloqué si le contrôle détecte une donnée privée.

## 7. Publier une version

Pour la première, les fichiers sont prêts. Pour les suivantes, changez `versionName` dans `version.properties`, ajoutez la section `## x.y.z` en tête de `CHANGELOG.md`, validez et envoyez. Puis :

```powershell
git tag v1.0.0
```

```powershell
git push origin v1.0.0
```

Suivez l'onglet **Actions**. L'APK apparaît ensuite dans **Releases**.

## Installer la version définitive

Le prototype (« Échéo » signé avec une clé d'essai) et la version définitive sont deux applications distinctes. Exportez une sauvegarde depuis le prototype, installez la version publiée, importez la sauvegarde, puis désinstallez le prototype.
