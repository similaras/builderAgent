FROM php:8.6-apache

RUN a2enmod rewrite vhost_alias headers

COPY apache.conf /etc/apache2/sites-available/000-default.conf
COPY errors/ /var/www/rootdock-errors/

RUN apache2ctl configtest
