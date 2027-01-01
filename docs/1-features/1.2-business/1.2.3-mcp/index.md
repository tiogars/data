# Alimenter les données avec n8n et MCP

Le serveur MCP permet à un agent n8n de **proposer** la création de GTIN, de briques et de marques. Une proposition n’est pas un enregistrement métier : elle doit être approuvée par une personne. Les modifications, suppressions et images de briques ne sont pas prises en charge par ces outils.

## Paramétrer un client

1. Connectez-vous avec un compte **ADMIN**. Ouvrez **Paramétrage MCP** dans le menu.
2. Ajoutez un client, par exemple `n8n-production`, et sélectionnez uniquement les outils dont il a besoin. Activez le client puis le serveur.
3. Générez un jeton et copiez-le immédiatement dans les **identifiants n8n**. La valeur ne sera pas affichée de nouveau : l’application ne conserve que son empreinte.
4. Dans le nœud **MCP Client** ou **MCP Client Tool** de n8n, choisissez **Streamable HTTP**, saisissez `https://<hôte-du-gateway>/mcp` et sélectionnez **Access token** ou **Bearer Auth** (le libellé dépend de la version). Collez le jeton seul, sans préfixe `Bearer`, dans le champ d’identifiant. N’utilisez pas **Sign in through browser** ni **API key**.
5. Actualisez la liste des outils et déposez une proposition de test. Si le nœud ne sait se connecter qu’en SSE historique, utilisez un nœud ou une version n8n prenant en charge Streamable HTTP.

| Outil | Champs |
| --- | --- |
| `propose_gtin` | `requestKey`, `code`, `description` facultative |
| `propose_brick` | `requestKey`, `number`, `title`, `tags` facultatives |
| `propose_brand` | `requestKey`, `name`, `description` facultative |

Chaque appel retourne un identifiant de proposition et un statut. Utilisez une `requestKey` stable provenant du workflow pour réessayer **le même dépôt**. Envoyez une nouvelle clé pour une nouvelle proposition ou un contenu corrigé ; une clé déjà utilisée avec un contenu différent est refusée.

## Examiner les propositions

Le rôle local **MCP_REVIEWER** (affiché **Validation MCP** dans la gestion des comptes) donne accès à la file, mais pas au paramétrage. Le rôle **ADMIN** ne donne pas implicitement le droit de validation.

Dans **Validation MCP**, ouvrez une proposition et vérifiez les champs. **Approuver** déclenche les mêmes validations qu’une création manuelle. Si elles échouent, la proposition reste en attente et aucun enregistrement n’est créé. **Refuser** nécessite un motif ; l’agent peut ensuite soumettre une nouvelle proposition corrigée. Désactiver MCP bloque les nouveaux dépôts mais laisse la file existante accessible.

## Renouveler et révoquer

- Un jeton est valable au plus **90 jours**. Il ne se renouvelle pas automatiquement.
- Lors d’une rotation, vous pouvez conserver le jeton précédent pendant **15 minutes** au maximum, sans prolonger son échéance. Mettez à jour l’identifiant n8n, testez la connexion, puis révoquez l’ancien jeton sans attendre si le test réussit.
- Utilisez **Révoquer** immédiatement en cas de perte du secret. La désactivation d’un client bloque tous ses jetons tant qu’il reste désactivé. Pour empêcher leur réutilisation après réactivation, révoquez-les.
- Ne placez jamais le jeton dans un workflow exporté, une invite de modèle ou une URL.

## Déployer sans Keycloak

Publiez le gateway **derrière un point d’entrée HTTPS**. Ne publiez pas `data-server` sur Internet et n’autorisez pas l’accès au port interne du gateway depuis des réseaux non approuvés. Le transport ne requiert pas de CORS ; par défaut toute requête MCP comportant un en-tête `Origin` est refusée. Si un client utilise cet en-tête, définissez `data.mcp.allowed-origins` avec une liste séparée par virgules d’origines HTTPS exactes et de confiance.

Utilisez un administrateur local existant ou initialisez-en un au premier démarrage : configurez `data.auth.bootstrap.username` et `data.auth.bootstrap.password-file` côté serveur. Le second paramètre est le chemin d’un **fichier secret lisible uniquement par le service**, contenant un mot de passe d’au moins 16 caractères. Cette initialisation ne modifie aucun compte si un administrateur existe déjà. Une fois le compte créé, retirez les paramètres et le fichier secret du déploiement. Dans l’application Web, désactivez l’authentification OIDC depuis **Configuration URL d’authentification**, puis connectez-vous sur `/login`. Sur le gateway, laissez `DATA_GATEWAY_AUTH_LOCAL_ENABLED=true` ; si Keycloak est absent, configurez `DATA_GATEWAY_AUTH_OIDC_ENABLED=false`.

Si les humains utilisent déjà OIDC, configurez côté serveur `data.mcp.oidc.issuer`, `data.mcp.oidc.jwk-set-uri`, `data.mcp.oidc.client-id` et `data.mcp.oidc.audience`. L’IdP doit inclure l’audience configurée dans le jeton d’accès et attribuer `gateway-admin` pour le paramétrage ou `mcp-reviewer` pour la décision. Le jeton d’agent n’utilise pas cet IdP.

## Dépannage

- **401** sur `/mcp` : vérifiez le mode Bearer, la date d’expiration, la révocation et l’activation du serveur et du client.
- **403** sur `/mcp` : vérifiez si le client envoie un `Origin` absent de la liste autorisée. Un outil qui n’apparaît pas dans n8n peut aussi avoir été retiré des permissions du client.
- **403** sur un écran : vérifiez le rôle du compte humain utilisé.
- **429** : ralentissez les requêtes n8n et réessayez un dépôt avec la même clé. La limite par défaut est de 60 requêtes par minute et par adresse vue par le gateway ; plusieurs clients derrière un même proxy peuvent partager la limite.
