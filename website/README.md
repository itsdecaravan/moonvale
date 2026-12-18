# Moonvale website

A plain static site: `index.html`, `style.css`, `script.js` and `assets/`. No build step, no database,
no web fonts or scripts from other sites.

Preview it on your PC:

```powershell
python -m http.server 8090 --directory website
```

Then open http://localhost:8090.

## Hosting on a Raspberry Pi (nginx)

On the Pi, install nginx once:

```bash
sudo apt update && sudo apt install -y nginx
sudo mkdir -p /var/www/moonvale
sudo chown $USER /var/www/moonvale
```

From your PC, copy the site over. Replace `pi@192.168.1.50` with your Pi's user and address:

```powershell
scp -r website/index.html website/style.css website/script.js website/assets pi@192.168.1.50:/var/www/moonvale/
```

On the Pi, create `/etc/nginx/sites-available/moonvale`:

```nginx
server {
    listen 80;
    server_name _;            # or your domain, e.g. moonvale.example.com
    root /var/www/moonvale;
    index index.html;

    # small security headers; the site loads nothing from other domains
    add_header Content-Security-Policy "default-src 'self'; img-src 'self'; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'" always;
    add_header X-Content-Type-Options nosniff always;
    add_header Referrer-Policy no-referrer always;

    location /assets/ { expires 7d; }
}
```

Enable it:

```bash
sudo ln -sf /etc/nginx/sites-available/moonvale /etc/nginx/sites-enabled/moonvale
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
```

To put it on the internet with HTTPS without opening ports on your router, a Cloudflare Tunnel
(`cloudflared`) is the simplest option. Ask before exposing anything from your home network.

## Before launch

- The **Download** button says "coming soon". When there's a Windows installer, change the
  `<span class="btn btn-primary is-soon">` in `index.html` into a link to it.
- Add a Discord or GitHub link in the footer once you want them public.
